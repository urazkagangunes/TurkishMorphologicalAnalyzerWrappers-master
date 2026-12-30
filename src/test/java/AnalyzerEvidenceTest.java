import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Wrappers.*;
import Wrappers.MorTur.MorTurSegmenter;
import Wrappers.Sak.SakOfflineWrapper;
import com.google.gson.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import static org.junit.Assert.*;
import static Wrappers.AnalyzerOutputException.Kind.*;
import static Wrappers.WordAnalyses.Status.*;

public class AnalyzerEvidenceTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static WordAnalyses[] read(boolean hfst, String text, String... tokens) throws IOException {
        return TransducerOutput.read(new BufferedReader(new StringReader(text)), Arrays.asList(tokens),
                hfst, new MorTurSegmenter()::ExtractRoot);
    }

    @Test public void transducersRequireOneBlockPerOccurrenceAndAnEchoOnEveryLine() throws Exception {
        WordAnalyses[] results = read(false, "ev\tev<N>\r\nev\tev<V>\r\n\r\nev\t+?", "ev", "ev");
        assertEquals(2, results[0].Parses.length);
        assertEquals(UNKNOWN, results[1].status());
        assertEquals("ev\t+?", results[1].RawExpression);
        assertEquals(1, read(true, "ev\tev<NOM>\t0.000\n", "ev")[0].Parses.length);
        assertEquals(MISSING_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> read(false, "ev\tev<N>\n\n", "ev", "su")).kind);
        for (String bad : List.of("su\tsu<N>", "ev\tev<N>\nsu\tsu<N>", "ev\t+?\n\nsu\t+?")) {
            assertEquals(MISALIGNED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                    () -> read(false, bad, "ev")).kind);
        }
        for (String bad : List.of("ev", "ev\t", "ev\tev", "ev\tev<broken<N>", "ev\tev<N>\tev",
                "ev\t+?\nev\tev<N>", "ev\tev<N>\nev\tev\t+?", "ev\tsu\t+?")) {
            assertEquals(MALFORMED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                    () -> read(true, bad, "ev")).kind);
        }
    }

    @Test public void archivedHfstProbeRetainsOrderedCandidatesAndUnknowns() throws Exception {
        JsonObject data;
        try (Reader reader = Files.newBufferedReader(Paths.get("docs/llm/archive/mortur-probe/responses.json"))) {
            data = JsonParser.parseReader(reader).getAsJsonObject();
        }
        String[] tokens = BenchmarkRun.JSON.fromJson(data.get("tokens"), String[].class);
        WordAnalyses[] results = read(true, data.get("hfst").getAsString(), tokens);
        assertEquals(60, results.length);
        JsonArray cached = data.getAsJsonArray("java");
        int index = 0, unknown = 0;
        for (WordAnalyses result : results) {
            if (result.status() == UNKNOWN) {
                JsonArray empty = cached.get(index++).getAsJsonArray();
                assertEquals(result.Word, empty.get(0).getAsString());
                assertEquals(0, empty.get(1).getAsInt());
                assertEquals(0, result.Parses.length);
                unknown++;
            } else {
                assertEquals(ANALYSIS, result.status());
                for (int i = 0; i < result.Parses.length; i++) {
                    JsonArray item = cached.get(index++).getAsJsonArray();
                    assertEquals(result.Word, item.get(0).getAsString());
                    assertEquals(i + 1, item.get(1).getAsInt());
                    assertEquals(item.get(3).getAsString(), result.Parses[i].Expression);
                }
            }
        }
        assertEquals(34, unknown);
        assertEquals(cached.size(), index);
    }

    private SakOfflineWrapper sak(String... lines) throws IOException {
        Path file = temp.newFile().toPath();
        Files.write(file, Arrays.asList(lines));
        return new SakOfflineWrapper(file.toString());
    }

    @Test public void sakDistinguishesAbsentSpellingFromHeaderWithoutCandidates() throws Exception {
        WordAnalyses[] rows = new SakOfflineWrapper("Resources/Sak/Cases1-parsed.txt")
                .Analyze(List.of("Aada", "ademoğulları", "Ab"));
        assertEquals(EMPTY, rows[0].status());
        assertEquals(SOURCE_MISSING, rows[1].status());
        assertEquals(ANALYSIS, rows[2].status());
        assertEquals(MALFORMED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> sak("ev", "invalid")).kind);
        assertEquals(MISALIGNED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> sak("ev", "", "ev", "('ev[Noun]', 1)")).kind);
    }

    private static JsonObject manifest(String mode, String system) {
        JsonObject meta = new JsonObject();
        meta.addProperty("mode", mode);
        meta.addProperty("analyzer", system);
        meta.addProperty("journal", 1);
        meta.addProperty("analyzer_evidence", 1);
        meta.addProperty("batch", 2);
        return meta;
    }

    @Test public void benchmarkKeepsTheFullDenominatorAndExcludesUnavailableFromUnparsed() throws Exception {
        List<Input> inputs = new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs().subList(0, 2);
        Path dir = temp.newFolder().toPath();
        JsonObject meta = manifest("benchmark", "sak");
        meta.addProperty("expected", inputs.size());
        meta.addProperty("sha256", MainExcelLlamaParseOnly.benchmarkHash());
        BenchmarkRun.run(dir, meta, inputs, null, sak(inputs.get(0).token, ""));
        List<String> rows = Files.readAllLines(dir.resolve("casediagnostics.tsv"));
        assertTrue(rows.get(1).contains("\tNO_ANALYSIS\tEMPTY\tfalse\t"));
        assertTrue(rows.get(2).contains("\tSOURCE_MISSING\tSOURCE_MISSING\tfalse\t"));
        String totals = Files.readAllLines(dir.resolve("candidates.tsv")).stream()
                .filter(s -> s.startsWith("sak\tALL\t")).findFirst().orElseThrow();
        assertTrue(totals.startsWith("sak\tALL\t2\t1\t100.0\t"));
        assertTrue(totals.endsWith("\t1\t1"));
        assertTrue(Files.readAllLines(dir.resolve("averages.tsv")).stream()
                .anyMatch(s -> s.startsWith("sak\tALL\tBENCHMARK\t0\t2\t")));
        BenchmarkRun.tables(List.of(BenchmarkRun.replay(dir, inputs))).export(dir);
        JsonObject saved = RunJournal.checked(Files.readAllLines(dir.resolve("predictions.jsonl")).get(1));
        assertThrows(IOException.class, () -> BenchmarkRun.restore(saved, true, false));
        saved.remove("analyzer_status");
        assertThrows(IOException.class, () -> BenchmarkRun.restore(saved, true, true));
        assertEquals(0, BenchmarkRun.restore(saved, false, true).Parses.length);
        saved.addProperty("analyzer_status", "UNKNOWN");
        assertThrows(IOException.class, () -> BenchmarkRun.restore(saved, true, true));
    }

    @Test public void missingSurfaceSourceAndMalformedCandidatesStopBeforeBatchCommit() throws Exception {
        Path input = temp.newFile().toPath(), dir = temp.newFolder().toPath();
        Files.write(input, List.of("ev", "su"));
        JsonObject meta = manifest("surface", "sak");
        IOException missing = assertThrows(IOException.class,
                () -> SurfaceRun.run(dir, meta, "lines", input, sak("ev", "")));
        assertEquals(MISSING_SOURCE, ((AnalyzerOutputException) missing.getCause()).kind);
        assertFalse(Files.exists(dir.resolve("coverage.tsv")));
        assertEquals(0, Files.size(dir.resolve("predictions.jsonl")));
        List<List<Object>> failures = new ArrayList<>();
        BenchmarkDiagnostics.readAttempts(dir, "sak", failures);
        assertEquals(1, failures.size());
        assertEquals("MISSING_SOURCE", failures.get(0).get(3));
        assertEquals("su", failures.get(0).get(7));
        IExternalMorphologicalAnalyzer invalid = new IExternalMorphologicalAnalyzer() {
            public void Init() { }
            public WordAnalyses[] Analyze(List<String> words) {
                return new WordAnalyses[]{new WordAnalyses("ev", new WordParse[0]),
                        new WordAnalyses("su", new WordParse[]{new WordParse("su+?")})};
            }
        };
        IOException bad = assertThrows(IOException.class,
                () -> SurfaceRun.run(dir, meta, "lines", input, invalid));
        assertEquals(MALFORMED_OUTPUT, ((AnalyzerOutputException) bad.getCause()).kind);
        assertEquals(0, Files.size(dir.resolve("predictions.jsonl")));
    }

    @Test public void interruptedBenchmarkReplaysOnlyCommittedRowsAndKeepsNativeUnknownEvidence() throws Exception {
        List<Input> inputs = new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs().subList(0, 3);
        Path dir = temp.newFolder().toPath();
        JsonObject meta = manifest("benchmark", "trmorph");
        List<String> calls = new ArrayList<>();
        IExternalMorphologicalAnalyzer fake = new IExternalMorphologicalAnalyzer() {
            public void Init() { }
            public WordAnalyses[] Analyze(List<String> words) {
                calls.addAll(words);
                if (calls.size() == 3) {
                    throw new AnalyzerOutputException(MISALIGNED_OUTPUT, words.get(0), "Wrong echo", "su\tsu<N>");
                }
                return words.stream().map(w -> WordAnalyses.noResult(w, UNKNOWN, w + "\t+?"))
                        .toArray(WordAnalyses[]::new);
            }
        };
        assertThrows(IOException.class, () -> BenchmarkRun.run(dir, meta, inputs, null, fake));
        assertEquals(2, Files.readAllLines(dir.resolve("predictions.jsonl")).size());
        BenchmarkRun.run(dir, meta, inputs, null, fake);
        assertEquals(List.of(inputs.get(0).token, inputs.get(1).token, inputs.get(2).token, inputs.get(2).token), calls);
        assertEquals(3, Files.readAllLines(dir.resolve("casediagnostics.tsv")).stream()
                .filter(s -> s.contains("\tEXPLICIT_UNKNOWN\tUNKNOWN\tfalse\t0\t")).count());
        String attempt = Files.readAllLines(dir.resolve("failedattempts.tsv")).get(1);
        assertTrue(attempt.contains("\tMISALIGNED_OUTPUT\tIS_OA:3\t1\t"));
        assertTrue(attempt.endsWith("\t" + inputs.get(2).token + "\tsu\\tsu<N>"));
    }

    @Test public void surfaceCountsAndUnknownEvidenceSurviveRestart() throws Exception {
        Path file = temp.newFile().toPath();
        Files.write(file, List.of("ev", "su", "göl"));
        IExternalMorphologicalAnalyzer fake = new IExternalMorphologicalAnalyzer() {
            public void Init() { }
            public WordAnalyses[] Analyze(List<String> words) {
                return words.stream().map(w -> w.equals("ev") ? new WordAnalyses(w, new WordParse[]{new WordParse("ev<N>", "ev")})
                        : w.equals("su") ? WordAnalyses.noResult(w, UNKNOWN, "su\t+?")
                        : new WordAnalyses(w, new WordParse[0])).toArray(WordAnalyses[]::new);
            }
        };
        for (String format : List.of("lines", "whitespace")) {
            Path dir = temp.newFolder().toPath();
            JsonObject meta = manifest("surface", "fake");
            SurfaceRun.run(dir, meta, format, file, fake);
            SurfaceRun.run(dir, meta, format, file, null);
            assertTrue(Files.readAllLines(dir.resolve("analyzer-status.tsv")).get(1).endsWith("\t3\t1\t1\t1"));
            JsonObject batch = RunJournal.checked(Files.readAllLines(dir.resolve("predictions.jsonl")).get(0));
            assertEquals("[2]", batch.get("unknown_ids").toString());
            if (format.equals("lines")) {
                WordAnalyses unknown = BenchmarkRun.restore(batch.getAsJsonArray("records").get(1).getAsJsonObject(), true, false);
                assertEquals(UNKNOWN, unknown.status());
                assertEquals("su\t+?", unknown.RawExpression);
            }
        }
    }
}
