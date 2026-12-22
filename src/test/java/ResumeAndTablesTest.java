import Tests.*;
import Tests.LlamaParseOnlyRunner.Input;
import Wrappers.*;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import Wrappers.Sak.SakOfflineWrapper;
import com.google.gson.JsonObject;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.Assert.*;

public class ResumeAndTablesTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();
    private static List<Input> inputs;
    @BeforeClass public static void examples() throws Exception {
        List<Input> all = new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs();
        inputs = List.of(all.get(0), all.get(1), all.get(2), all.get(28900-26));
    }

    private static JsonObject manifest() {
        JsonObject meta = new JsonObject();
        meta.addProperty("mode", "benchmark");
        meta.addProperty("journal", 1);
        meta.addProperty("batch", 2);
        meta.addProperty("analyzer", "stub");
        return meta;
    }

    private static final class Stub implements IExternalMorphologicalAnalyzer {
        final List<String> called = new ArrayList<>();
        int failAfter = 2;
        public void Init() { }
        public WordAnalyses[] Analyze(List<String> words) {
            if (called.size() >= failAfter) throw new IllegalStateException("simulated crash");
            called.addAll(words);
            return words.stream().map(w -> new WordAnalyses(w, w.equals("ahengi")
                    ? new WordParse[]{new WordParse("ahengi+NOUN", "ahengi"), new WordParse("ahenk+NOUN", "ahenk")}
                    : new WordParse[0])).toArray(WordAnalyses[]::new);
        }
    }

    @Test public void interruptedAnalyzerAndSurfaceBatchesResumeWithoutRepeatingSavedInputs() throws Exception {
        Path dir = folder.newFolder().toPath();
        JsonObject meta = manifest();
        meta.addProperty("commit", "original");
        Stub stub = new Stub();
        assertThrows(IOException.class, () -> BenchmarkRun.run(dir, meta, inputs, null, stub));
        assertFalse(Files.exists(dir.resolve("metrics.tsv")));
        assertEquals(2, Files.readAllLines(dir.resolve("predictions.jsonl")).size());
        Stub after = new Stub();
        meta.addProperty("commit", "documentation-only-change");
        BenchmarkRun.run(dir, meta, inputs, null, after);
        assertTrue(Files.readAllLines(dir.resolve("versions.tsv")).get(1).startsWith("stub\toriginal\t"));
        assertEquals(List.of(inputs.get(2).token, "ahengi"), after.called);
        List<String> attempts = Files.readAllLines(dir.resolve("failedattempts.tsv"));
        assertEquals(2, attempts.size());
        assertTrue(attempts.get(1).contains("\tWRAPPER_ERROR\tIS_OA:3\t2\t"));
        assertEquals(5, Files.readAllLines(dir.resolve("casediagnostics.tsv")).size());
        BenchmarkRun.run(dir, meta, inputs, null, after);
        assertEquals(2, after.called.size());
        assertTrue(Files.readAllLines(dir.resolve("averages.tsv")).contains(
                "stub\tALL\tCOVERAGE\t1\t4\t25.0\t2\t2\t50.0"));
        assertTrue(Files.readAllLines(dir.resolve("averages.tsv")).contains(
                "stub\tALL\tANY\t1\t1\t100.0\t1\t2\t100.0"));
        assertTrue(Files.readAllLines(dir.resolve("propernames.tsv")).contains(
                "stub\tCOVERAGE\t1\t4\t25.0\t0\t3\t0.0\t1\t1\t100.0"));
        Path file = folder.newFile().toPath();
        Files.write(file, List.of("\uFEFFtoken", "abc", "abc", "", "ahengi", "ev"));
        Path surface = folder.newFolder().toPath();
        meta.addProperty("mode", "surface");
        assertThrows(IOException.class, () -> SurfaceRun.run(surface, meta, "types", file, new Stub()));
        Stub resumed = new Stub();
        SurfaceRun.run(surface, meta, "types", file, resumed);
        assertEquals(List.of("ahengi", "ev"), resumed.called);
        assertTrue(Files.readAllLines(surface.resolve("coverage.tsv")).get(1).endsWith("\t4\t1\t3\t25.0000\t75.0000"));
        assertTrue(Files.readAllLines(surface.resolve("runtime.tsv")).get(1).contains("\t75.0000\t2\t2\t"));
        Files.write(file, List.of("token", "changed"));
        assertThrows(IOException.class, () -> SurfaceRun.run(surface, meta, "types", file, new Stub()));
    }

    @Test public void modelServiceErrorsAreRetriedButInvalidOutputsAndAbstentionsAreFinal() throws Exception {
        Path dir = folder.newFolder().toPath();
        JsonObject meta = manifest();
        meta.remove("analyzer");
        meta.add("requestTemplate", new LlamaTurkishWrapper("llama3.1:8b", MorphologyPrompt.ZERO).request("{{TOKEN}}"));
        meta.addProperty("condition", "ZERO");
        AtomicInteger calls = new AtomicInteger();
        assertThrows(IOException.class, () -> BenchmarkRun.run(dir, meta, inputs, token -> {
            int index = calls.getAndIncrement();
            if (index == 0) return LlamaTurkishWrapper.decode("{\"done\":true,\"response\":\"{\"}");
            if (index == 1) return LlamaTurkishWrapper.decode("{\"done\":true,\"response\":\"{\\\"parsed\\\":false,\\\"expression\\\":\\\"\\\"}\"}");
            return LlamaTurkishWrapper.decode("{\"error\":\"offline\"}");
        }, null));
        assertEquals(3, calls.get());
        Path log = dir.resolve("predictions.jsonl");
        Files.write(log, new byte[]{'{', '"', (byte) 0xc3}, StandardOpenOption.APPEND);
        JsonObject altered = meta.deepCopy();
        altered.addProperty("digest", "different");
        assertThrows(IOException.class, () -> BenchmarkRun.run(dir, altered, inputs, null, null));
        List<String> retried = new ArrayList<>();
        BenchmarkRun.run(dir, meta, inputs, word -> {
            retried.add(word);
            return LlamaTurkishWrapper.decode("{\"done\":true,\"response\":\"{\\\"parsed\\\":true,\\\"expression\\\":\\\"ahenk+NOUN\\\"}\"}");
        }, null);
        assertEquals(List.of(inputs.get(2).token, "ahengi"), retried);
        assertTrue(Files.readAllLines(dir.resolve("failedattempts.tsv")).get(1).contains("\tAPI_ERROR\tIS_OA:3\t1\t"));
        assertEquals(5, Files.readAllLines(dir.resolve("casediagnostics.tsv")).size());
        assertEquals(4, Files.readAllLines(log).size());
        try (java.util.stream.Stream<Path> files = Files.list(dir)) {
            assertEquals(1, files.filter(p -> p.getFileName().toString().startsWith("interrupted-")).count());
        }
        assertTrue(Files.readAllLines(dir.resolve("format.tsv")).stream().anyMatch(row ->
                row.startsWith("llama3.1:8b/ZERO\tALL\t4\t3\t3\t75.0\t75.0\t66.6667\t2\t1\t0\t1\t")));
        try (XSSFWorkbook book = new XSSFWorkbook(Files.newInputStream(dir.resolve("tables.xlsx")))) {
            for (String name : List.of("Metrics", "Averages", "ProperNames", "Candidates", "Format")) {
                assertNotNull(book.getSheet(name));
            }
        }
        List<String> damaged = Files.readAllLines(log);
        damaged.set(0, damaged.get(0).replace("Aada", "wrong"));
        Files.write(log, damaged);
        assertThrows(IOException.class, () -> BenchmarkRun.run(dir, meta, inputs, null, null));
    }

    @Test public void lockedDirectoryCannotHaveTwoWriters() throws Exception {
        Path dir = folder.newFolder().toPath();
        try (RunJournal first = new RunJournal(dir, manifest())) {
            assertThrows(OverlappingFileLockException.class, () -> new RunJournal(dir, manifest()));
        }
    }

    @Test public void sakPreservesAllCandidatesAndFinalRecord() throws Exception {
        Path file = folder.newFile().toPath();
        Files.write(file, List.of("kalem", "('kalem[Noun]', 1)", "('kal[Noun]', 2)", "", "son", "('son[Adj]', 3)"));
        WordAnalyses[] rows = new SakOfflineWrapper(file.toString()).Analyze(List.of("kalem", "son"));
        assertEquals("kalem", rows[0].Parses[0].Root);
        assertEquals("kal", rows[0].Parses[1].Root);
        assertEquals("son", rows[1].Parses[0].Root);
    }
}
