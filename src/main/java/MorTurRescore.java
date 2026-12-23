import Tests.BenchmarkReport;
import Tests.BenchmarkScore;
import Tests.LlamaParseOnlyRunner.Input;
import Tests.ReviewTables;
import Wrappers.MorTur.MorTurSegmenter;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Paired offline replay. The only change between the two scores is the extracted root. */
final class MorTurRescore {
    private static final String INPUT_HASH = "078219114218a55cafe091eba7d07c1d2b6dbb40ca1faa0ee884a2089c45dd30";
    private final MorTurSegmenter segmenter = new MorTurSegmenter();
    private final BenchmarkReport before = new BenchmarkReport(), after = new BenchmarkReport();
    private final Map<String, Counts> groups = new LinkedHashMap<>();
    private final List<List<Object>> decisions = new ArrayList<>(), changes = new ArrayList<>(),
            projections = new ArrayList<>();

    static ReviewTables compare(List<Input> inputs, Path archive) throws IOException {
        if (!MainExcelLlamaParseOnly.benchmarkHash().equals(INPUT_HASH)) {
            throw new IOException("This replay requires the archived cases3.xlsx");
        }
        MorTurRescore replay = new MorTurRescore();
        Iterator<String> batches = rows(archive, "batches", "group\tinput_file\tinput_sha256\toutput_file\toutput_sha256\tstderr_bytes");
        Iterator<String> ledger = rows(archive, "cases", "case_id\traw_status\traw_count\tworkbook_count\tbenchmark_pass");
        Iterator<String> expressions = rows(archive, "expressions", "case_id\tposition\texpression");
        int index = 0;
        for (String group : BenchmarkScore.CATEGORIES) {
            String[] batch = next(batches, group, 6);
            StringJoiner tokens = new StringJoiner("\n");
            StringBuilder hfst = new StringBuilder();
            while (index < inputs.size() && inputs.get(index).CategoryID.equals(group)) {
                Input input = inputs.get(index++);
                tokens.add(input.token);
                String[] row = next(ledger, input.id, 5);
                int n = Integer.parseInt(row[2]);
                if (n < 0 || n > 22601 || !row[1].equals(n == 0 ? "+?" : "CANDIDATES")) {
                    throw new IOException("Invalid archived count at " + input.id);
                }
                // Reconstruct the original per-occurrence HFST blocks, including unknown responses.
                if (n == 0) hfst.append(input.token).append('\t').append(input.token).append("\t+?\n\n\n\n");
                WordParse[] old = new WordParse[n], updated = new WordParse[n];
                for (int i = 0; i < n; i++) {
                    String[] item = next(expressions, input.id, 3);
                    String expr = item[2];
                    if (!item[1].equals(Integer.toString(i + 1)) || expr.indexOf('<') <= 0) {
                        throw new IOException("Invalid candidate at " + input.id);
                    }
                    hfst.append(input.token).append('\t').append(expr).append('\n');
                    String stem = expr.substring(0, expr.indexOf('<'));
                    int brace = stem.indexOf('{');
                    String legacy = (brace > 0 ? stem.substring(0, brace) : stem).trim();
                    old[i] = new WordParse(expr, legacy);
                    updated[i] = new WordParse(expr, replay.segmenter.ExtractRoot(expr));
                    if (updated[i].Root == null || updated[i].Root.isEmpty()) {
                        throw new IOException("Unresolved archived stem at " + input.id + ": " + stem);
                    }
                }
                if (n > 0) hfst.append('\n');
                replay.score(input, old, updated, row[4]);
            }
            if (!RunJournal.hash(tokens.toString()).equals(batch[2]) || !RunJournal.hash(hfst.toString()).equals(batch[4])) {
                throw new IOException("Archived input or response hash mismatch in " + group);
            }
        }
        if (index != inputs.size() || batches.hasNext() || ledger.hasNext() || expressions.hasNext()) {
            throw new IOException("Unexpected extra rows in MorTur replay");
        }
        return replay.tables();
    }

    private static Iterator<String> rows(Path dir, String name, String header) throws IOException {
        Iterator<String> it = Files.readAllLines(dir.resolve(name + ".tsv")).iterator();
        if (!it.hasNext() || !it.next().equals(header)) throw new IOException("Wrong header in " + name);
        return it;
    }

    private static String[] next(Iterator<String> it, String key, int width) throws IOException {
        if (!it.hasNext()) throw new IOException("Missing row for " + key);
        String[] fields = it.next().split("\t", -1);
        if (fields.length != width || !fields[0].equals(key)) throw new IOException("Misaligned row for " + key);
        return fields;
    }

    private void score(Input input, WordParse[] old, WordParse[] updated, String stored) throws IOException {
        BenchmarkScore a = BenchmarkScore.evaluate(input, new WordAnalyses(input.token, old));
        BenchmarkScore b = BenchmarkScore.evaluate(input, new WordAnalyses(input.token, updated));
        if (!stored.equals(a.benchmarkPass ? "1" : "0") || a.candidates != b.candidates) {
            throw new IOException("Original score or candidate count differs at " + input.id);
        }
        before.add(input.CategoryID, a);
        after.add(input.CategoryID, b);
        boolean changedRoot = false;
        for (int i = 0; i < old.length; i++) {
            if (!old[i].Root.equals(updated[i].Root)) {
                changedRoot = true;
                projections.add(List.of(input.id, input.token, i + 1, old[i].Expression, old[i].Root, updated[i].Root));
            }
        }
        groups.computeIfAbsent(input.CategoryID, k -> new Counts()).add(a, b, changedRoot);
        groups.computeIfAbsent("ALL", k -> new Counts()).add(a, b, changedRoot);
        if (!input.CategoryID.equals("IS_OA")) {
            groups.computeIfAbsent("WITHOUT_IS_OA", k -> new Counts()).add(a, b, changedRoot);
        }
        decisions.add(List.of(input.id, input.token, a.hasReference ? input.Column1 : "NA", a.candidates,
                a.benchmarkPass, b.benchmarkPass, changedRoot));
        if (a.benchmarkPass != b.benchmarkPass) {
            int pos = b.benchmarkPass ? b.oracleIndex : a.oracleIndex;
            changes.add(List.of(input.id, input.token, input.Column1, b.benchmarkPass ? "GAIN" : "LOSS",
                    pos + 1, old[pos].Expression, old[pos].Root, updated[pos].Root));
        }
    }

    private static class Counts {
        int n, covered, old, updated, gain, loss, touched;
        void add(BenchmarkScore a, BenchmarkScore b, boolean changedRoot) {
            n++;
            if (a.candidates > 0) covered++;
            if (a.benchmarkPass) old++;
            if (b.benchmarkPass) updated++;
            if (changedRoot) touched++;
            if (b.benchmarkPass && !a.benchmarkPass) gain++;
            if (a.benchmarkPass && !b.benchmarkPass) loss++;
        }
        double percent(int count) {
            return Math.round(count * 1e6 / n) / 1e4;
        }
        List<Object> row(String group) {
            return List.of(group, n, covered, touched, old, percent(old), updated, percent(updated),
                    gain, loss, percent(updated - old));
        }
    }

    private ReviewTables tables() {
        ReviewTables tables = new ReviewTables();
        List<List<Object>> summary = new ArrayList<>();
        for (String group : BenchmarkScore.CATEGORIES) summary.add(groups.get(group).row(group));
        for (String scope : List.of("ALL", "WITHOUT_IS_OA")) summary.add(groups.get(scope).row(scope));
        tables.add("Comparison", List.of("scope", "n", "covered", "changed_root_cases", "old_pass", "old_pct",
                "new_pass", "new_pct", "gains", "losses", "delta_pp"), summary);
        tables.add("ChangedCases", List.of("case_id", "token", "reference", "change", "position",
                "native_expression", "old_root", "new_root"), changes);
        List<List<Object>> averages = before.averages("mortur_legacy");
        averages.addAll(after.averages("mortur_projected"));
        tables.add("Averages", BenchmarkReport.AVERAGES, averages);
        List<List<Object>> metrics = before.rows("mortur_legacy");
        metrics.addAll(after.rows("mortur_projected"));
        tables.add("Metrics", BenchmarkReport.HEADER, metrics);
        tables.add("RootChanges", List.of("case_id", "token", "position", "native_expression",
                "old_root", "new_root"), projections);
        tables.addTsv("CaseScores", List.of("case_id", "token", "reference", "candidates",
                "old_pass", "new_pass", "changed_root"), decisions);
        return tables;
    }
}
