import Wrappers.*;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Tables 8 and 9. One input file and one analyzer per run, with 64-bit occurrence counters. */
final class SurfaceRun {
    private long n, covered, unknown, candidates, nanos, batches;
    private final int size;
    private final IExternalMorphologicalAnalyzer analyzer;
    private final RunJournal journal;
    private final boolean keepExamples;
    private final List<String> words = new ArrayList<>();

    private SurfaceRun(JsonObject meta, IExternalMorphologicalAnalyzer analyzer, RunJournal journal) {
        this.size = meta.get("batch").getAsInt();
        this.analyzer = analyzer;
        this.journal = journal;
        this.keepExamples = "lines".equals(meta.get("format").getAsString());
    }

    static void run(Path dir, JsonObject meta, String format, Path file, IExternalMorphologicalAnalyzer analyzer)
            throws IOException {
        if (!List.of("lines", "types", "whitespace").contains(format)) throw new IOException("Expected lines, types or whitespace");
        meta.addProperty("input", file.getFileName().toString());
        meta.addProperty("sha256", RunJournal.hash(file));
        meta.addProperty("format", format);
        meta.addProperty("analyzer_evidence", 1);
        if (format.equals("lines")) meta.addProperty("word_list_evidence", 1);
        try (RunJournal journal = new RunJournal(dir, meta); BufferedReader in = Files.newBufferedReader(file)) {
            SurfaceRun run = new SurfaceRun(meta, analyzer, journal);
            boolean first = true;
            String line;
            while ((line = in.readLine()) != null) {
                if (first && line.startsWith("\uFEFF")) line = line.substring(1);
                line = line.trim();
                if (line.isEmpty()) continue;
                if (first && format.equals("types")) {
                    if (!line.equals("token")) throw new IOException("Missing token header");
                    first = false;
                    continue;
                }
                first = false;
                if (format.equals("whitespace")) {
                    for (String word : line.split("\\s+")) run.push(word);
                } else run.push(line);
            }
            run.flush();
            if (journal.next() != null || run.n == 0) throw new IOException("Unexpected batch count or empty input");
            run.export(meta, dir);
        }
    }

    private void push(String word) throws IOException {
        words.add(word);
        if (words.size() == size) flush();
    }

    private void flush() throws IOException {
        if (words.isEmpty()) return;
        String key = RunJournal.hash(String.join("\n", words));
        JsonObject row = journal.next();
        if (row == null) {
            long start = System.nanoTime();
            WordAnalyses[] batch = BenchmarkRun.analyze(analyzer, words, journal, Long.toString(n + 1));
            long duration = System.nanoTime() - start;
            JsonArray missing = new JsonArray();
            JsonArray markers = new JsonArray();
            JsonArray examples = new JsonArray();
            long parses = 0;
            for (int i = 0; i < batch.length; i++) {
                int count = Tests.BenchmarkScore.candidateCount(batch[i]);
                parses += count;
                if (count == 0) missing.add(n + i + 1);
                if (batch[i].status() == WordAnalyses.Status.UNKNOWN) markers.add(n + i + 1);
                if (keepExamples) {
                    JsonObject record = new JsonObject();
                    record.addProperty("token", words.get(i));
                    BenchmarkRun.saveAnalysis(record, batch[i], false);
                    examples.add(record);
                }
            }
            row = new JsonObject();
            row.addProperty("first", n + 1);
            row.addProperty("n", batch.length);
            row.addProperty("input_sha256", key);
            row.addProperty("analyzer_ns", duration);
            row.addProperty("candidates", parses);
            row.add("unparsed_ids", missing);
            row.add("unknown_ids", markers);
            if (keepExamples) row.add("records", examples);
            journal.append(row);
        } else {
            verifySavedBatch(row);
        }
        if (row.get("first").getAsLong() != n + 1 || row.get("n").getAsInt() != words.size()
                || !key.equals(row.get("input_sha256").getAsString())) throw new IOException("Mismatched input batch");
        if (keepExamples && (!row.has("records") || row.getAsJsonArray("records").size() != words.size())) {
            throw new IOException("Missing word-list evidence");
        }
        batches++;
        n += words.size();
        covered += words.size() - row.getAsJsonArray("unparsed_ids").size();
        unknown += row.getAsJsonArray("unknown_ids").size();
        nanos = Math.addExact(nanos, row.get("analyzer_ns").getAsLong());
        candidates = Math.addExact(candidates, row.get("candidates").getAsLong());
        words.clear();
        if (batches % 1000 == 0) System.out.println("Inputs " + n);
    }

    private BitSet positions(JsonObject row, String name) throws IOException {
        if (!row.has(name) || !row.get(name).isJsonArray()) throw new IOException("Missing " + name);
        BitSet positions = new BitSet(words.size());
        for (JsonElement value : row.getAsJsonArray(name)) {
            long pos = value.getAsLong() - n - 1;
            if (pos < 0 || pos >= words.size() || positions.get((int)pos)) throw new IOException("Invalid " + name);
            positions.set((int)pos);
        }
        return positions;
    }

    private void verifySavedBatch(JsonObject row) throws IOException {
        BitSet missing = positions(row, "unparsed_ids");
        BitSet markers = positions(row, "unknown_ids");
        for (int i = markers.nextSetBit(0); i >= 0; i = markers.nextSetBit(i + 1)) {
            if (!missing.get(i)) throw new IOException("Unknown marker counted as covered");
        }
        if (!keepExamples) return;
        JsonArray records = row.getAsJsonArray("records");
        if (records == null || records.size() != words.size()) throw new IOException("Missing word-list evidence");
        long parses = 0;
        for (int i = 0; i < words.size(); i++) {
            WordAnalyses item = BenchmarkRun.restore(records.get(i).getAsJsonObject(), true, false);
            if (!words.get(i).equals(item.Word) || missing.get(i) != (item.Parses.length == 0)
                    || markers.get(i) != (item.status() == WordAnalyses.Status.UNKNOWN)) {
                throw new IOException("Inconsistent word-list evidence at " + (n + i + 1));
            }
            parses += item.Parses.length;
        }
        if (parses != row.get("candidates").getAsLong()) throw new IOException("Wrong candidate total");
    }

    private void export(JsonObject meta, Path dir) throws IOException {
        double seconds = nanos / 1e9;
        String base = meta.get("input").getAsString() + "\t" + meta.get("analyzer").getAsString()
                + "\t" + meta.get("format").getAsString() + "\t" + n + "\t" + covered + "\t" + (n - covered)
                + String.format(Locale.ROOT, "\t%.4f\t%.4f", covered * 100.0 / n, (n-covered) * 100.0 / n);
        String header = "input\tsystem\tunit\tn\tcovered\tunparsed\tcoverage_pct\tunparsed_pct";
        RunJournal.writeOnce(dir.resolve("coverage.tsv"), header + "\n" + base + "\n");
        RunJournal.writeOnce(dir.resolve("analyzer-status.tsv"),
                "input\tsystem\tunit\tn\tANALYSIS\tEMPTY\tUNKNOWN\n"
                + meta.get("input").getAsString() + "\t" + meta.get("analyzer").getAsString() + "\t"
                + meta.get("format").getAsString() + "\t" + n + "\t" + covered + "\t"
                + (n - covered - unknown) + "\t" + unknown + "\n");
        RunJournal.writeOnce(dir.resolve("runtime.tsv"), header + "\tcandidates\tbatches\tanalyzer_sec\tinputs_per_sec\n"
                + base + "\t" + candidates + "\t" + batches + "\t" + seconds + "\t" + (seconds > 0 ? n/seconds : "NA") + "\n");
    }
}
