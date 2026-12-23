import Tests.BenchmarkScore;
import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Tests.ReviewTables;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.MorTur.MorTurSegmenter;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.gson.JsonObject;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;

public class BenchmarkDiagnosticsTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private static final Map<String, Input> cases = new HashMap<>();

    @BeforeClass public static void load() throws Exception {
        for (Input input : new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs()) {
            cases.put(input.id, input);
        }
    }

    private static void add(BenchmarkDiagnostics run, String id, WordParse... parses) {
        Input input = cases.get(id);
        WordAnalyses analysis = new WordAnalyses(input.token, parses);
        run.add(input, analysis, BenchmarkScore.evaluate(input, analysis), null);
    }

    private static void llm(BenchmarkDiagnostics run, String id, String content) {
        Input input = cases.get(id);
        JsonObject envelope = new JsonObject();
        envelope.addProperty("done", true);
        envelope.addProperty("response", content);
        LlamaTurkishWrapper.Prediction p = LlamaTurkishWrapper.decode(envelope.toString());
        WordAnalyses analysis = p.asAnalysis(input.token);
        run.add(input, analysis, BenchmarkScore.evaluate(input, analysis), p);
    }

    private static List<Map<String,String>> read(Path dir, String name) throws IOException {
        List<String> lines = Files.readAllLines(dir.resolve(name + ".tsv"));
        String[] header = lines.get(0).split("\t");
        List<Map<String,String>> result = new ArrayList<>();
        for (String line : lines.subList(1, lines.size())) {
            String[] fields = line.split("\t", -1);
            assertEquals(header.length, fields.length);
            Map<String,String> row = new HashMap<>();
            for (int i=0; i<fields.length; i++) row.put(header[i], fields[i]);
            result.add(row);
        }
        return result;
    }

    @Test public void decisionsAreExhaustiveAndKeepTheOriginalOracle() throws Exception {
        BenchmarkDiagnostics analyzer = new BenchmarkDiagnostics("mortur");
        BenchmarkDiagnostics model = new BenchmarkDiagnostics("model/ZERO");
        add(analyzer, "IS_OA:1", new WordParse("aa<NOM>", "aa"));
        add(analyzer, "IS_KG:1", new WordParse("aheng<NOM>", "aheng"), new WordParse("ahenk<NOM>", "ahenk"));
        add(analyzer, "IS_KG:2", new WordParse("CENK<NOM>", "CENK"));
        add(analyzer, "IS_BI_SI:2", new WordParse("acemlale<NOM>", "acemlale"));
        String nativeExpr = "alko{rEÜ}l<NOM><Num:Sg><Poss:No><Case:Nom><NPRED><Prsn:3p>";
        add(analyzer, "IS_UU:8", new WordParse(nativeExpr, new MorTurSegmenter().ExtractRoot(nativeExpr)));
        add(analyzer, "F_GUDO:1", new WordParse("unmapped", null));
        add(analyzer, "IS_OA:2");
        llm(model, "IS_OA:1", "{\"parsed\":false,\"expression\":\"\"}");
        llm(model, "IS_KG:1", "{\"parsed\":true,\"expression\":\"ahenk+NOUN\"}");
        llm(model, "IS_KG:2", "{");
        llm(model, "IS_BI_SI:2", "[]");
        llm(model, "IS_UU:8", "{\"parsed\":true,\"expression\":\"bad\"}");
        llm(model, "F_GUDO:1", "{\"parsed\":true,\"expression\":\"di+VERB\"}");
        llm(model, "IS_OA:2", "{\"parsed\":true,\"expression\":\"aaden+NOUN\"}");
        ReviewTables table = new ReviewTables();
        BenchmarkDiagnostics.tables(table, List.of(analyzer, model));
        Path dir = temp.newFolder().toPath();
        table.export(dir);
        List<Map<String,String>> rows = read(dir, "casediagnostics");
        assertEquals(14, rows.size());
        assertEquals("COVERED", rows.get(0).get("outcome"));
        assertEquals("ABSTENTION", rows.get(1).get("outcome"));
        assertEquals("ALTERNATIVE_CANDIDATE", rows.get(2).get("outcome"));
        assertEquals("2", rows.get(2).get("normalized_match_position"));
        assertEquals("ahenk", rows.get(2).get("evidence_root"));
        assertEquals("FIRST_MATCH", rows.get(3).get("outcome"));
        assertEquals("REPRESENTATION_MISMATCH", rows.get(4).get("outcome"));
        assertEquals("false", rows.get(4).get("benchmark_pass"));
        assertEquals("TOLERANCE_ONLY", rows.get(6).get("outcome"));
        assertEquals("true", rows.get(6).get("benchmark_pass"));
        assertEquals("FIRST_MATCH", rows.get(8).get("outcome"));
        assertEquals("alkol", rows.get(8).get("first_root"));
        assertEquals(nativeExpr, rows.get(8).get("first_expression"));
        assertEquals("true", rows.get(8).get("marker_review"));
        assertEquals("ROOT_UNAVAILABLE", rows.get(10).get("outcome"));
        assertEquals("NO_ANALYSIS", rows.get(12).get("outcome"));
        assertEquals("INVALID_JSON", rows.get(5).get("status"));
        assertEquals("{", rows.get(5).get("rejected_response"));
        assertEquals("3", rows.get(5).get("prediction_line"));
        assertEquals("INVALID_SCHEMA", rows.get(7).get("status"));
        assertEquals("INVALID_EXPRESSION", rows.get(9).get("status"));
        assertEquals(3, rows.stream().filter(r -> r.get("outcome").equals("FORMAT_ERROR")).count());
        for (Map<String,String> summary : read(dir, "errorsummary")) {
            int total = 0;
            for (BenchmarkDiagnostics.Outcome outcome : BenchmarkDiagnostics.Outcome.values()) {
                total += Integer.parseInt(summary.get(outcome.name()));
            }
            assertEquals(Integer.parseInt(summary.get("n")), total);
            if (summary.get("scope").equals("ALL")) {
                assertEquals("7", summary.get("n"));
                assertEquals(summary.get("system").equals("mortur") ? "3" : "5", summary.get("benchmark_failed"));
            }
        }
        assertEquals(rows, read(dir, "matchedcases"));
        try (InputStream stream = Files.newInputStream(dir.resolve("tables.xlsx"));
             XSSFWorkbook book = new XSSFWorkbook(stream)) {
            assertEquals(rows.size(), book.getSheet("MatchedCases").getLastRowNum());
            assertNotNull(book.getSheet("ErrorSummary"));
            assertNull(book.getSheet("CaseDiagnostics"));
        }
        BenchmarkDiagnostics wrong = new BenchmarkDiagnostics("other");
        add(wrong, "IS_KG:1");
        assertThrows(IOException.class, () -> BenchmarkDiagnostics.tables(new ReviewTables(), List.of(model, wrong)));
    }

    private static void list(Path dir, Path input, String system, int batch, String... hits) throws Exception {
        JsonObject manifest = new JsonObject();
        manifest.addProperty("batch", batch);
        manifest.addProperty("analyzer", system);
        manifest.addProperty("mode", "surface");
        Set<String> success = Set.of(hits);
        SurfaceRun.run(dir, manifest, "lines", input, new IExternalMorphologicalAnalyzer() {
            public void Init() { }
            public WordAnalyses[] Analyze(List<String> tokens) {
                return tokens.stream().map(token -> new WordAnalyses(token, success.contains(token)
                        ? new WordParse[]{new WordParse(token + "+NOUN", token)} : new WordParse[0]))
                        .toArray(WordAnalyses[]::new);
            }
        });
    }

    @Test public void surfaceComparisonPairsOccurrencesAcrossDifferentBatchSizes() throws Exception {
        Path input = temp.newFile().toPath(), left = temp.newFolder().toPath(), right = temp.newFolder().toPath();
        Files.write(input, List.of("ev","ağaç","ev","","kitap","göl"));
        list(left, input, "left", 2, "ev", "kitap");
        list(right, input, "right", 3, "ağaç", "kitap");
        Path out = temp.getRoot().toPath().resolve("comparison");
        MainExcelLlamaParseOnly.main(new String[]{"--surface-tables", out.toString(), left.toString(), right.toString()});
        Map<String,String> pair = read(out, "surfacepairs").get(0);
        assertEquals("5", pair.get("n"));
        assertEquals("2", pair.get("left_only"));
        for (String field : List.of("right_only", "both_covered", "neither")) assertEquals("1", pair.get(field));
        assertEquals(8, read(out, "surfaceexamples").size());
        assertEquals("ev+NOUN", read(out, "surfaceexamples").get(0).get("first_expression"));
        Files.write(input, List.of("ev", "ev"));
        Path different = temp.newFolder().toPath();
        list(different, input, "other", 2, "ev");
        assertThrows(IOException.class, () -> SurfaceComparison.compare(new String[]{left.toString(), different.toString()}));
        Files.write(right.resolve("predictions.jsonl"), List.of());
        assertThrows(IOException.class, () -> SurfaceComparison.compare(new String[]{left.toString(), right.toString()}));
    }
}
