import Tests.BenchmarkScore;
import Tests.ReviewTables;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.gson.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Stream aligned word-list outputs. Repeated tokens have different occurrence IDs. */
final class SurfaceComparison implements Closeable {
    private final String system, input, hash;
    private final boolean checked;
    private final long n, covered;
    private final BufferedReader reader;
    private JsonArray records = new JsonArray();
    private int offset;
    private long hits;

    private SurfaceComparison(Path dir) throws IOException {
        JsonObject meta;
        try (Reader in = Files.newBufferedReader(dir.resolve("manifest.json"))) {
            meta = JsonParser.parseReader(in).getAsJsonObject();
        }
        if (!meta.has("word_list_evidence") || !meta.get("mode").getAsString().equals("surface")
                || !meta.get("format").getAsString().equals("lines")) throw new IOException("Missing word-list records: " + dir);
        system = meta.get("analyzer").getAsString();
        checked = meta.has("analyzer_evidence");
        input = meta.get("input").getAsString();
        hash = meta.get("sha256").getAsString();
        List<String> lines = Files.readAllLines(dir.resolve("coverage.tsv"));
        if (lines.size() != 2) throw new IOException("Incomplete coverage: " + dir);
        String[] values = lines.get(1).split("\t");
        if (values.length != 8 || !input.equals(values[0]) || !system.equals(values[1]) || !"lines".equals(values[2])) {
            throw new IOException("Wrong coverage file: " + dir);
        }
        n = Long.parseLong(values[3]);
        covered = Long.parseLong(values[4]);
        Path log = dir.resolve("predictions.jsonl");
        try (RandomAccessFile source = new RandomAccessFile(log.toFile(), "r")) {
            if (n < 1 || source.length() == 0) throw new IOException("Empty word-list log: " + dir);
            source.seek(source.length() - 1);
            if (source.read() != '\n') throw new IOException("Uncommitted word-list batch: " + dir);
        }
        reader = Files.newBufferedReader(log);
    }

    private WordAnalyses next(long id) throws IOException {
        if (offset == records.size()) {
            String line = reader.readLine();
            if (line == null) throw new IOException("Missing batch at " + id);
            JsonObject batch = RunJournal.checked(line);
            records = batch.getAsJsonArray("records");
            if (batch.get("first").getAsLong() != id || records.size() != batch.get("n").getAsInt()
                    || records.size() == 0) throw new IOException("Invalid batch at " + id);
            offset = 0;
        }
        JsonObject record = records.get(offset++).getAsJsonObject();
        return BenchmarkRun.restore(record, checked, false);
    }

    @Override public void close() throws IOException { reader.close(); }

    static ReviewTables compare(String[] directories) throws IOException {
        List<SurfaceComparison> runs = new ArrayList<>();
        List<List<Object>> attempts = new ArrayList<>();
        Set<String> systems = new HashSet<>();
        try {
            for (String dir : directories) {
                SurfaceComparison run = new SurfaceComparison(Paths.get(dir));
                runs.add(run);
                BenchmarkDiagnostics.readAttempts(Paths.get(dir), run.system, attempts);
                if (!systems.add(run.system) || run.n != runs.get(0).n || !run.hash.equals(runs.get(0).hash)) {
                    throw new IOException("Duplicate analyzer or different input file: " + dir);
                }
            }
            ReviewTables tables = paired(runs);
            BenchmarkDiagnostics.attemptTable(tables, attempts);
            return tables;
        } finally {
            for (SurfaceComparison run : runs) run.close();
        }
    }

    private static ReviewTables paired(List<SurfaceComparison> runs) throws IOException {
        SurfaceComparison base = runs.get(0);
        int size = runs.size();
        long[][] both = new long[size][size];
        List<List<Object>> examples = new ArrayList<>(), summary = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        WordAnalyses[] values = new WordAnalyses[size];
        int[] counts = new int[size];
        for (long id = 1; id <= base.n; id++) {
            boolean select = false;
            for (int i = 0; i < size; i++) {
                SurfaceComparison run = runs.get(i);
                values[i] = run.next(id);
                if (!values[i].Word.equals(values[0].Word)) throw new IOException("Token mismatch at " + id);
                counts[i] = BenchmarkScore.candidateCount(values[i]);
                if (counts[i] > 0) run.hits++;
                for (int j = 0; j < i; j++) {
                    boolean left = counts[j] > 0, right = counts[i] > 0;
                    if (left && right) both[j][i]++;
                    select |= seen.add(j + "/" + i + "/" + left + "/" + right);
                }
            }
            if (select) {
                for (int i = 0; i < size; i++) {
                    WordParse first = values[i].Parses.length == 0 ? null : values[i].Parses[0];
                    examples.add(List.of(base.input, id, values[i].Word, runs.get(i).system, counts[i],
                            first == null || first.Expression == null ? "NA" : first.Expression,
                            first == null || first.Root == null ? "NA" : first.Root,
                            runs.get(i).checked ? values[i].status().name() : "LEGACY"));
                }
            }
        }
        for (int i = 0; i < size; i++) {
            SurfaceComparison run = runs.get(i);
            if (run.hits != run.covered || run.offset != run.records.size() || run.reader.readLine() != null) {
                throw new IOException("Coverage or row count mismatch: " + run.system);
            }
            for (int j = 0; j < i; j++) {
                long shared = both[j][i], left = runs.get(j).hits - shared, right = run.hits - shared;
                summary.add(List.of(base.input, base.hash, runs.get(j).system, run.system, base.n, shared,
                        left, right, base.n - shared - left - right));
            }
        }
        ReviewTables result = new ReviewTables();
        result.add("SurfacePairs", List.of("input", "sha256", "left", "right", "n", "both_covered",
                "left_only", "right_only", "neither"), summary);
        result.add("SurfaceExamples", List.of("input", "occurrence_id", "token", "system", "candidates",
                "first_expression", "first_root", "analyzer_status"), examples);
        return result;
    }
}
