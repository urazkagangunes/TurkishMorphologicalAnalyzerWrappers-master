import Tests.*;
import Tests.LlamaParseOnlyRunner.Input;
import Wrappers.*;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Prediction;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Status;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** The same validated rows drive checkpoint recovery, offline scoring and paper tables. */
final class BenchmarkRun {
    static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();
    private final String system;
    private final JsonObject manifest;
    private final boolean llm;
    private final String model;
    private final PromptSensitivity.Series promptSeries;
    private final BenchmarkDiagnostics diagnostics;
    private final BenchmarkReport report = new BenchmarkReport();
    private final Map<String, int[]> statuses = new LinkedHashMap<>();
    private final List<List<Object>> examples = new ArrayList<>();

    BenchmarkRun(JsonObject meta) throws IOException {
        manifest = meta;
        llm = meta.has("requestTemplate");
        if (llm) {
            JsonObject request = meta.getAsJsonObject("requestTemplate");
            model = request.get("model").getAsString();
            MorphologyPrompt condition = MorphologyPrompt.valueOf(meta.get("condition").getAsString());
            LlamaTurkishWrapper adapter = new LlamaTurkishWrapper(model, condition);
            if (!MainExcelLlamaParseOnly.MODELS.containsValue(model) || !adapter.request("{{TOKEN}}").equals(request)) {
                throw new IOException("Unrecognized model or prompt settings");
            }
            system = adapter.systemName();
            promptSeries = new PromptSensitivity.Series(model, condition, meta);
        } else {
            model = null;
            promptSeries = null;
            system = meta.get("analyzer").getAsString();
        }
        diagnostics = new BenchmarkDiagnostics(system);
    }

    private String field(String name) {
        return manifest.has(name) ? manifest.get(name).getAsString() : "NA";
    }

    void verifySelection(String[] command, String source) throws IOException {
        String expected = command[0].equals("--run")
                ? MainExcelLlamaParseOnly.MODELS.get(command[1]) + "/" + command[2] : command[1];
        if (!system.equals(expected) || !field("source_sha256").equals(source)
                || (!llm && command.length == 4 && !RunJournal.hash(Paths.get(command[3])).equals(field("resource_sha256")))) {
            throw new IOException("Saved run does not match selection: " + expected);
        }
    }

    private static JsonObject key(Input input) {
        JsonObject row = new JsonObject();
        row.addProperty("id", input.id);
        row.addProperty("token", input.token);
        return row;
    }

    private void accept(Input input, JsonObject row) throws IOException {
        if (!input.id.equals(row.get("id").getAsString()) || !input.token.equals(row.get("token").getAsString())) {
            throw new IOException("Unexpected ID or token at " + input.id);
        }
        WordAnalyses analysis;
        Prediction result = null;
        if (llm) {
            JsonObject saved = row.getAsJsonObject("prediction");
            if (!saved.has("raw")) throw new IOException("Missing response at " + input.id);
            String raw = saved.get("raw").getAsString();
            result = LlamaTurkishWrapper.decode(raw);
            if (result.status == Status.API_ERROR || result.status == Status.TRANSPORT_ERROR
                    || !JSON.toJsonTree(result).equals(saved)) {
                throw new IOException("Failed or inconsistent prediction at " + input.id);
            }
            JsonObject envelope = JsonParser.parseString(raw).getAsJsonObject();
            if (envelope.has("model") && !model.equals(envelope.get("model").getAsString())) {
                throw new IOException("Unexpected model at " + input.id);
            }
            analysis = result.asAnalysis(input.token);
            count(input.CategoryID, result.status);
            count("ALL", result.status);
            if (!input.CategoryID.equals("IS_OA")) count("WITHOUT_IS_OA", result.status);
        } else {
            WordParse[] parses = JSON.fromJson(row.get("parses"), WordParse[].class);
            if (parses == null) throw new IOException("Missing candidates at " + input.id);
            analysis = new WordAnalyses(input.token, parses);
        }
        BenchmarkScore score = BenchmarkScore.evaluate(input, analysis);
        diagnostics.add(input, analysis, score, result);
        if (llm) promptSeries.add(input, result, score);
        report.add(input.CategoryID, score);
        // Preselected physical IDs are identical across systems, regardless of their success.
        int example = input.CategoryID.equals("IS_UU") ? 5
                : List.of("IS_BI_SI", "F_UD").contains(input.CategoryID) ? 2 : 1;
        if (input.id.equals(input.CategoryID + ":" + example)) {
            String expected = score.hasReference ? input.Column1 : "NA";
            String rule = score.hasReference ? "any root = " + expected : "nonempty parse array";
            if (input.CategoryID.equals("IS_BI_SI")) rule += " or " + expected.substring(0, expected.length() - 2);
            WordParse first = analysis.Parses.length == 0 ? null : analysis.Parses[0];
            String root = first == null || first.Root == null ? "NA" : first.Root;
            String expression = first == null || first.Expression == null ? "NA" : first.Expression;
            examples.add(List.of(system, input.id, input.token, expected, rule, expression, root,
                    root.equals("NA") ? "NA" : BenchmarkScore.normalize(root), score.candidates, score.benchmarkPass,
                    score.hasReference ? score.firstMatch : "NA", score.hasReference ? score.anyMatch : "NA"));
        }
    }

    private void count(String group, Status status) {
        statuses.computeIfAbsent(group, k -> new int[Status.values().length])[status.ordinal()]++;
    }

    static void run(Path dir, JsonObject meta, List<Input> inputs, Function<String, Prediction> predict,
                    IExternalMorphologicalAnalyzer analyzer) throws IOException {
        try (RunJournal journal = new RunJournal(dir, meta)) {
            BenchmarkRun run = new BenchmarkRun(journal.original);
            int i = 0;
            JsonObject old;
            while ((old = journal.next()) != null) {
                if (i >= inputs.size()) throw new IOException("Too many saved cases");
                run.accept(inputs.get(i++), old);
            }
            System.out.println(run.system + " saved " + i + "/" + inputs.size());
            while (i < inputs.size()) {
                Input input = inputs.get(i);
                if (run.llm) {
                    JsonObject row = key(input);
                    Prediction result = predict.apply(input.token);
                    row.add("prediction", JSON.toJsonTree(result));
                    if (result.status == Status.API_ERROR || result.status == Status.TRANSPORT_ERROR) {
                        journal.failure(row);
                        throw new IOException("Service error at " + input.id + ". Repeat the same command to retry.");
                    }
                    run.accept(input, row);
                    journal.append(row);
                    i++;
                } else {
                    int end = Math.min(inputs.size(), i + meta.get("batch").getAsInt());
                    List<String> tokens = inputs.subList(i, end).stream().map(x -> x.token).collect(Collectors.toList());
                    WordAnalyses[] batch = analyze(analyzer, tokens, journal, input.id);
                    for (WordAnalyses analysis : batch) {
                        Input current = inputs.get(i++);
                        JsonObject row = key(current);
                        row.add("parses", JSON.toJsonTree(analysis.Parses));
                        if (analysis.RawExpression != null) row.addProperty("raw", analysis.RawExpression);
                        run.accept(current, row);
                        journal.append(row);
                    }
                }
                if (i % 100 == 0 || i == inputs.size()) System.out.println(run.system + " " + i + "/" + inputs.size());
            }
            run.diagnostics.attempts(dir);
            tables(List.of(run)).export(dir);
        }
    }

    static WordAnalyses[] analyze(IExternalMorphologicalAnalyzer analyzer, List<String> words,
                                  RunJournal journal, String id) throws IOException {
        try {
            WordAnalyses[] results;
            if (analyzer instanceof Wrappers.GoogleAnalyzer.GoogleAnalyzerWrapper
                    || analyzer instanceof Wrappers.MorTur.MorTurWrapper) {
                // These adapters group outputs by spelling. Repeated keys would pool candidate lists.
                results = new WordAnalyses[words.size()];
                for (int start = 0; start < words.size();) {
                    Set<String> keys = new HashSet<>();
                    int end = start;
                    while (end < words.size() && keys.add(words.get(end))) end++;
                    WordAnalyses[] part = analyzer.Analyze(words.subList(start, end));
                    if (part == null || part.length != end - start) throw new IOException("Wrong sub-batch length");
                    System.arraycopy(part, 0, results, start, part.length);
                    start = end;
                }
            } else results = analyzer.Analyze(words);
            if (results == null || results.length != words.size()) throw new IOException("Wrong batch length");
            for (int i = 0; i < words.size(); i++) {
                if (results[i] == null || results[i].Parses == null || !words.get(i).equals(results[i].Word)) {
                    throw new IOException("Invalid analyzer result at batch position " + i);
                }
            }
            return results;
        } catch (IOException | RuntimeException e) {
            JsonObject error = new JsonObject();
            error.addProperty("first", id);
            error.addProperty("batchSize", words.size());
            error.addProperty("error", e.toString());
            journal.failure(error);
            throw new IOException("Uncommitted batch starting at " + id, e);
        }
    }

    static BenchmarkRun replay(Path dir, List<Input> inputs) throws Exception {
        JsonObject meta;
        try (Reader reader = Files.newBufferedReader(dir.resolve("manifest.json"))) {
            meta = JsonParser.parseReader(reader).getAsJsonObject();
        }
        if (!"benchmark".equals(meta.get("mode").getAsString())
                || meta.get("expected").getAsInt() != inputs.size()
                || !MainExcelLlamaParseOnly.benchmarkHash().equals(meta.get("sha256").getAsString())) {
            throw new IOException("Manifest does not match the benchmark");
        }
        BenchmarkRun run = new BenchmarkRun(meta);
        Path log = dir.resolve("predictions.jsonl");
        if (meta.has("journal")) {
            try (RandomAccessFile file = new RandomAccessFile(log.toFile(), "r")) {
                if (file.length() == 0) throw new IOException("No committed predictions");
                file.seek(file.length() - 1);
                if (file.read() != '\n') throw new IOException("Uncommitted final row. Resume first.");
            }
        }
        try (BufferedReader reader = Files.newBufferedReader(log)) {
            for (Input input : inputs) {
                String line = reader.readLine();
                if (line == null) throw new IOException("Missing prediction at " + input.id);
                run.accept(input, meta.has("journal") ? RunJournal.checked(line) : JsonParser.parseString(line).getAsJsonObject());
            }
            if (reader.readLine() != null) throw new IOException("Unexpected extra predictions");
        }
        run.diagnostics.attempts(dir);
        return run;
    }

    void score(Path output) throws IOException {
        report.writeTsv(system, output);
    }

    static ReviewTables tables(List<BenchmarkRun> runs) throws IOException {
        Map<String, BenchmarkReport> reports = new LinkedHashMap<>();
        List<String> header = new ArrayList<>(List.of("system", "group", "n", "complete_json", "schema_ok",
                "complete_json_pct", "schema_ok_pct", "analysis_given_schema_pct"));
        for (Status status : Status.values()) header.add(status.name());
        header.addAll(List.of("analysis_pct", "abstained_pct"));
        List<List<Object>> rows = new ArrayList<>();
        for (BenchmarkRun run : runs) {
            if (reports.put(run.system, run.report) != null) throw new IOException("Duplicate system: " + run.system);
            run.statuses.forEach((group, c) -> {
                int n = Arrays.stream(c).sum();
                int analyzed = c[Status.ANALYSIS.ordinal()];
                int schema = analyzed + c[Status.ABSTAINED.ordinal()] + c[Status.INVALID_EXPRESSION.ordinal()];
                int valid = schema + c[Status.INVALID_SCHEMA.ordinal()];
                List<Object> row = new ArrayList<>(List.of(run.system, group, n, valid, schema,
                        pct(valid, n), pct(schema, n), pct(analyzed, schema)));
                for (int count : c) row.add(count);
                row.add(pct(analyzed, n));
                row.add(pct(c[Status.ABSTAINED.ordinal()], n));
                rows.add(row);
            });
        }
        ReviewTables tables = new ReviewTables(reports);
        List<List<Object>> versions = new ArrayList<>();
        for (BenchmarkRun run : runs) {
            versions.add(List.of(run.system, run.field("commit"), run.field("dirty"), run.field("source_sha256"),
                    run.field("sha256"), run.field("java"), run.field("artifact"), run.field("artifact_sha256"),
                    run.field("resource"), run.field("resource_sha256"), run.field("ollama"), run.field("digest"),
                    run.field("condition"), run.field("batch")));
        }
        tables.add("Versions", List.of("system", "commit", "dirty", "source_sha256", "input_sha256", "java",
                "library", "library_sha256", "resource", "resource_sha256", "ollama", "model_digest",
                "condition", "batch_size"), versions);
        List<List<Object>> examples = new ArrayList<>();
        for (BenchmarkRun run : runs) examples.addAll(run.examples);
        tables.add("Examples", List.of("system", "case_id", "input", "reference", "pass_rule",
                "first_expression", "first_root", "normalized_root", "candidate_count", "pass", "first", "any"), examples);
        if (!rows.isEmpty()) tables.add("Format", header, rows);
        BenchmarkDiagnostics.tables(tables, runs.stream().map(r -> r.diagnostics).collect(Collectors.toList()));
        List<PromptSensitivity.Series> series = new ArrayList<>();
        for (BenchmarkRun run : runs) if (run.llm) series.add(run.promptSeries);
        PromptSensitivity.addTables(tables, series);
        return tables;
    }

    private static Object pct(int n, int d) {
        if (d == 0) return "NA";
        return Math.round(1000000.0 * n / d) / 10000.0;
    }
}
