import Tests.BenchmarkScore;
import Tests.LlamaParseOnlyRunner.Input;
import Tests.ReviewTables;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Prediction;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Status;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.IntStream;
import java.util.stream.Stream;

/** Diagnostic labels describe observed evidence. They never alter the benchmark decision. */
final class BenchmarkDiagnostics {
    private static final String NA = "NA";
    private static final List<String> HEADER = List.of("case_id", "group", "token", "reference", "system",
            "outcome", "status", "benchmark_pass", "candidates", "first_expression", "first_root",
            "first_normalized", "normalized_match_position", "oracle_match_position", "evidence_position",
            "evidence_expression", "evidence_root", "marker_review", "validation_error",
            "rejected_response", "prediction_line");

    enum Outcome {
        COVERED, FIRST_MATCH, ALTERNATIVE_CANDIDATE, TOLERANCE_ONLY,
        REPRESENTATION_MISMATCH, ROOT_MISMATCH, ROOT_UNAVAILABLE, NO_ANALYSIS, FORMAT_ERROR, ABSTENTION,
        EXPLICIT_UNKNOWN, SOURCE_MISSING
    }

    private static String text(String value) {
        return value == null || value.trim().isEmpty() ? NA : value;
    }

    private static Object position(int index) {
        return index < 0 ? NA : index + 1;
    }

    private static final class Entry {
        final Input input;
        final BenchmarkScore score;
        final Outcome outcome;
        final String status, error, expression, root, evidenceExpression, evidenceRoot, rejected;
        final int evidenceIndex;
        final boolean marker;

        Entry(Input input, WordAnalyses analysis, BenchmarkScore score, Prediction prediction, boolean mortur,
              boolean checked) {
            this.input = input;
            this.score = score;
            WordParse[] parses = analysis.Parses;
            WordParse first = parses.length == 0 ? null : parses[0];
            status = prediction != null ? prediction.status.name() : checked ? analysis.status().name() : "LEGACY";
            error = prediction == null ? NA : text(prediction.error);
            if (prediction != null && prediction.status != Status.ANALYSIS && prediction.raw != null) {
                JsonObject envelope = JsonParser.parseString(prediction.raw).getAsJsonObject();
                rejected = envelope.has("response") && envelope.get("response").isJsonPrimitive()
                        ? envelope.get("response").getAsString() : NA;
            } else rejected = NA;
            expression = first == null ? NA : text(first.Expression);
            root = first == null ? NA : text(first.Root);
            int marked = -1, missingRoot = -1;
            for (int i = 0; i < parses.length; i++) {
                WordParse parse = parses[i];
                if (parse == null || parse.Expression == null || parse.Expression.trim().isEmpty()) continue;
                if (missingRoot < 0 && (parse.Root == null || parse.Root.trim().isEmpty())) missingRoot = i;
                if (mortur && marked < 0) {
                    int brace = parse.Expression.indexOf('{'), tag = parse.Expression.indexOf('<');
                    if (brace >= 0 && (tag < 0 || brace < tag)) marked = i;
                }
            }
            marker = marked >= 0;
            if (prediction != null && prediction.status == Status.ABSTAINED) outcome = Outcome.ABSTENTION;
            else if (prediction != null && prediction.status != Status.ANALYSIS) outcome = Outcome.FORMAT_ERROR;
            else if (score.sourceMissing) outcome = Outcome.SOURCE_MISSING;
            else if (analysis.status() == WordAnalyses.Status.UNKNOWN) outcome = Outcome.EXPLICIT_UNKNOWN;
            else if (score.candidates == 0) outcome = Outcome.NO_ANALYSIS;
            else if (!score.hasReference) outcome = Outcome.COVERED;
            else if (score.anyMatch && !score.benchmarkPass) outcome = Outcome.REPRESENTATION_MISMATCH;
            else if (score.firstMatch) outcome = Outcome.FIRST_MATCH;
            else if (score.anyMatch) outcome = Outcome.ALTERNATIVE_CANDIDATE;
            else if (score.benchmarkPass) outcome = Outcome.TOLERANCE_ONLY;
            else if (missingRoot >= 0) outcome = Outcome.ROOT_UNAVAILABLE;
            else outcome = Outcome.ROOT_MISMATCH;

            int index = score.normalizedIndex;
            if (index < 0) index = score.oracleIndex;
            if (index < 0) index = missingRoot;
            if (index < 0) index = marked;
            if (index < 0 && first != null) index = 0;
            evidenceIndex = index;
            evidenceExpression = index < 0 ? NA : text(parses[index].Expression);
            evidenceRoot = index < 0 ? NA : text(parses[index].Root);
        }

        List<Object> row(String system, int line) {
            return List.of(input.id, input.CategoryID, input.token, score.hasReference ? input.Column1 : NA,
                    system, outcome.name(), status, score.benchmarkPass, score.candidates, expression, root,
                    root.equals(NA) ? NA : BenchmarkScore.normalize(root), position(score.normalizedIndex),
                    position(score.oracleIndex), position(evidenceIndex), evidenceExpression, evidenceRoot, marker, error,
                    rejected, line);
        }
    }

    private static final class Counts {
        final int[] byKind = new int[Outcome.values().length];
        int n, failed, later, marked;
        void add(Entry item) {
            n++;
            byKind[item.outcome.ordinal()]++;
            if (!item.score.benchmarkPass) failed++;
            if (item.score.normalizedIndex > 0) later++;
            if (item.marker) marked++;
        }
        List<Object> row(String system, String scope) {
            List<Object> row = new ArrayList<>(List.of(system, scope, n, failed, Math.round(1e6 * failed / n) / 1e4));
            for (int count : byKind) row.add(count);
            row.add(later);
            row.add(marked);
            return row;
        }
    }

    private final String system;
    private final boolean checked;
    private final List<Entry> entries = new ArrayList<>();
    private final Map<String, Counts> counts = new LinkedHashMap<>();
    private final List<List<Object>> failures = new ArrayList<>();

    BenchmarkDiagnostics(String system) {
        this(system, true);
    }

    BenchmarkDiagnostics(String system, boolean checked) {
        this.system = system;
        this.checked = checked;
    }

    void add(Input input, WordAnalyses analysis, BenchmarkScore score, Prediction prediction) {
        Entry item = new Entry(input, analysis, score, prediction, system.equals("mortur"), checked);
        entries.add(item);
        counts.computeIfAbsent(input.CategoryID, k -> new Counts()).add(item);
        counts.computeIfAbsent("ALL", k -> new Counts()).add(item);
        if (!input.CategoryID.equals("IS_OA")) counts.computeIfAbsent("WITHOUT_IS_OA", k -> new Counts()).add(item);
    }

    /** Retry events are counted separately. One failed batch is not a failure for every token. */
    void attempts(Path dir) throws IOException {
        readAttempts(dir, system, failures);
    }

    static void readAttempts(Path dir, String system, List<List<Object>> failures) throws IOException {
        try (Stream<Path> paths = Files.list(dir)) {
            for (Path file : (Iterable<Path>) paths.filter(p -> p.getFileName().toString().matches("failed-.*\\.json"))
                    .sorted()::iterator) {
                try (Reader reader = Files.newBufferedReader(file)) {
                    JsonObject record = JsonParser.parseReader(reader).getAsJsonObject();
                    boolean llm = record.has("prediction");
                    JsonObject reason = llm ? record.getAsJsonObject("prediction") : record;
                    failures.add(List.of(system, file.getFileName().toString(), record.get("time").getAsString(),
                            llm ? reason.get("status").getAsString()
                                    : reason.has("kind") ? reason.get("kind").getAsString() : "WRAPPER_ERROR",
                            record.get(llm ? "id" : "first").getAsString(), llm ? 1 : record.get("batchSize").getAsInt(),
                            reason.has("error") ? reason.get("error").getAsString() : NA,
                            record.has("token") ? record.get("token").getAsString() : NA,
                            record.has("evidence") ? record.get("evidence").getAsString() : NA));
                }
            }
        }
    }

    static void attemptTable(ReviewTables tables, List<List<Object>> attempts) {
        if (!attempts.isEmpty()) tables.add("FailedAttempts", List.of("system", "file", "time", "kind",
                "first_case_id", "batch_size", "reason", "token", "evidence"), attempts);
    }

    static void tables(ReviewTables tables, List<BenchmarkDiagnostics> runs) throws IOException {
        List<String> labels = new ArrayList<>(List.of("system", "scope", "n", "benchmark_failed", "failed_pct"));
        for (Outcome outcome : Outcome.values()) labels.add(outcome.name());
        labels.addAll(List.of("later_normalized_match", "marker_review"));
        List<List<Object>> summary = new ArrayList<>(), attempts = new ArrayList<>();
        List<Entry> base = runs.get(0).entries;
        for (BenchmarkDiagnostics run : runs) {
            if (run.entries.size() != base.size()) throw new IOException("Different input counts");
            run.counts.forEach((scope, count) -> summary.add(count.row(run.system, scope)));
            attempts.addAll(run.failures);
        }
        tables.add("ErrorSummary", labels, summary);
        attemptTable(tables, attempts);

        // Select the earliest physical row per category and observed outcome, plus disagreements.
        Set<String> seen = new HashSet<>();
        List<Integer> selected = new ArrayList<>();
        for (int i = 0; i < base.size(); i++) {
            Entry first = base.get(i);
            String prefix = first.input.CategoryID + "/";
            boolean include = false;
            for (BenchmarkDiagnostics run : runs) {
                Entry item = run.entries.get(i);
                if (!item.input.id.equals(first.input.id) || !item.input.token.equals(first.input.token)
                        || !item.input.Column1.equals(first.input.Column1)) throw new IOException("Different case at " + first.input.id);
                include |= seen.add(prefix + item.outcome + "/" + item.status);
                if (item.marker) include |= seen.add(prefix + "MARKER");
                if (item.score.benchmarkPass != first.score.benchmarkPass) include |= seen.add(prefix + "PASS_SPLIT");
                if ((item.score.candidates == 0) != (first.score.candidates == 0)) include |= seen.add(prefix + "COVERAGE_SPLIT");
            }
            if (include) selected.add(i);
        }
        tables.addDetail("MatchedCases", HEADER, () -> selected.stream()
                .flatMap(i -> runs.stream().map(run -> run.entries.get(i).row(run.system, i + 1))).iterator());
        tables.addTsv("CaseDiagnostics", HEADER, () -> IntStream.range(0, base.size()).boxed()
                .flatMap(i -> runs.stream().map(run -> run.entries.get(i).row(run.system, i + 1))).iterator());
    }
}
