import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.*;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

import static org.junit.Assert.*;
import static Wrappers.LlamaTurkish.MorphologyPrompt.*;

/** Eight physical inputs and simulated responses only. No Ollama metadata or inference. */
public class LlmEvaluationTest {
    private static final String SKIP = "{\"parsed\":false,\"expression\":\"\"}";
    private static final String BAD = "{\"parsed\":true,\"expression\":\"bad\"}";
    private static final String NAME = answer("aada");
    private static List<Input> inputs;
    private static String[] left, right;
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @BeforeClass public static void examples() throws Exception {
        List<Input> all = new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs();
        inputs = new ArrayList<>(all.subList(0, 4));
        inputs.addAll(all.stream().filter(x -> x.CategoryID.equals("IS_KG")).limit(4).collect(Collectors.toList()));
        assertEquals("ahenk", inputs.get(4).Column1);
        assertEquals("cenk", inputs.get(5).Column1);
        left = new String[]{NAME, SKIP, "{", "[]", answer("ahenk"), answer("wrong"), BAD, "TRUNCATED"};
        right = new String[]{SKIP, NAME, NAME, "{", answer("ahenk"), answer("cenk"), SKIP, SKIP};
    }

    private static String answer(String root) {
        return "{\"parsed\":true,\"expression\":\"" + root + "+NOUN\"}";
    }

    private BenchmarkRun replay(String alias, MorphologyPrompt prompt, List<Input> cases, String[] answers)
            throws Exception {
        Path dir = temp.newFolder().toPath();
        String tag = MainExcelLlamaParseOnly.MODELS.get(alias);
        JsonObject meta = new JsonObject();
        meta.addProperty("mode", "benchmark");
        meta.addProperty("expected", cases.size());
        meta.addProperty("sha256", MainExcelLlamaParseOnly.benchmarkHash());
        meta.addProperty("digest", "synthetic-" + tag);
        meta.addProperty("condition", prompt.name());
        meta.add("requestTemplate", new LlamaTurkishWrapper(tag, prompt).request("{{TOKEN}}"));
        Files.write(dir.resolve("manifest.json"), List.of(meta.toString()));
        List<String> log = new ArrayList<>();
        for (int i = 0; i < cases.size(); i++) {
            JsonObject outer = new JsonObject();
            outer.addProperty("model", tag);
            outer.addProperty("done", true);
            if ("TRUNCATED".equals(answers[i])) outer.addProperty("done_reason", "length");
            outer.addProperty("response", answers[i]);
            log.add(BenchmarkRun.JSON.toJson(Map.of("id", cases.get(i).id, "token", cases.get(i).token,
                    "prediction", LlamaTurkishWrapper.decode(outer.toString()))));
        }
        Files.write(dir.resolve("predictions.jsonl"), log);
        return BenchmarkRun.replay(dir, cases);
    }

    private static List<String> rows(Path out, String table) throws IOException {
        List<String> rows = Files.readAllLines(out.resolve(table + ".tsv"));
        int n = rows.get(0).split("\t", -1).length;
        for (String row : rows) assertEquals(row, n, row.split("\t", -1).length);
        return rows;
    }

    @Test public void denominatorsSeparateSchemaAbstentionAndRootEligibility() throws Exception {
        Path out = temp.newFolder().toPath();
        BenchmarkRun.tables(List.of(replay("llama", ZERO, inputs, left))).export(out);
        String all = "llama3.1:8b\tZERO\tALL\t";
        assertTrue(rows(out, "format").stream().anyMatch(r ->
                r.startsWith("llama3.1:8b/ZERO\tALL\t8\t6\t5\t75.0\t62.5\t60.0\t3\t1\t1\t1\t1\t1\t")));
        assertTrue(rows(out, "llmoutputs").contains(all + "8\t4\t4\t50.0\t3\t37.5\t1\t12.5\t75.0"));
        assertTrue(rows(out, "llmbenchmark").contains(all + "8\t2\t25.0\t4\t50.0\t3\t66.6667"));
        assertTrue(rows(out, "llmroots").contains(all + "8\t4\t1\t25.0\t2\t50.0\t2\t50.0"));
        assertTrue(rows(out, "llmroots").contains("llama3.1:8b\tZERO\tIS_OA\t4\t0\t0\tNA\t0\tNA\t0\tNA"));
        assertFalse(Files.exists(out.resolve("modelpairs.tsv")));
        String[] malformed = new String[inputs.size()];
        Arrays.fill(malformed, "{");
        Path empty = temp.newFolder().toPath();
        BenchmarkRun.tables(List.of(replay("llama", ZERO, inputs, malformed))).export(empty);
        assertTrue(rows(empty, "llmbenchmark").contains(all + "8\t0\t0.0\t0\tNA\t0\tNA"));
        Arrays.fill(malformed, SKIP);
        Path abstain = temp.newFolder().toPath();
        BenchmarkRun.tables(List.of(replay("llama", ZERO, inputs, malformed))).export(abstain);
        assertTrue(rows(abstain, "llmbenchmark").contains(all + "8\t0\t0.0\t8\t0.0\t0\tNA"));
    }

    @Test public void matchingPromptsUseOnlyCommonEligibleCases() throws Exception {
        BenchmarkRun a = replay("llama", ZERO, inputs, left);
        BenchmarkRun b = replay("qwen", ZERO, inputs, right);
        BenchmarkRun other = replay("aya", ONE_A, inputs, left);
        Path out = temp.newFolder().toPath();
        BenchmarkRun.tables(List.of(b, other, a)).export(out);
        List<String> pairs = rows(out, "modelpairs");
        assertEquals(1 + 4 * 9, pairs.size());
        String models = "\tllama3.1:8b\tqwen3:4b-instruct\t";
        assertTrue(pairs.contains("ZERO\tALL\tBENCHMARK" + models + "8\t2\t4\t1\t1\t3\t3\t25.0\t50.0\t25.0"));
        assertTrue(pairs.contains("ZERO\tALL\tBENCHMARK_BOTH_VALID" + models + "4\t2\t3\t1\t1\t2\t0\t50.0\t75.0\t25.0"));
        assertTrue(pairs.contains("ZERO\tALL\tBARE_FORM_BOTH_ANALYZED" + models
                + "2\t1\t2\t1\t0\t1\t0\t50.0\t100.0\t50.0"));
        assertTrue(pairs.contains("ZERO\tIS_OA\tBARE_FORM" + models + "0\t0\t0\t0\t0\t0\t0\tNA\tNA\tNA"));
        assertTrue(pairs.stream().noneMatch(r -> r.contains("aya-expanse")));
        List<Input> shuffled = new ArrayList<>(inputs);
        Collections.swap(shuffled, 0, 1);
        BenchmarkRun wrong = replay("aya", ZERO, shuffled, left);
        assertThrows(IOException.class, () -> BenchmarkRun.tables(List.of(a, wrong)));
    }

    @Test public void allConditionsExportTheSameNumbersInExcelAndTsv() throws Exception {
        List<BenchmarkRun> runs = new ArrayList<>();
        for (String alias : List.of("qwen", "llama", "aya")) {
            for (MorphologyPrompt p : values()) runs.add(replay(alias, p, inputs, alias.equals("llama") ? left : right));
        }
        Path out = temp.newFolder().toPath();
        BenchmarkRun.tables(runs).export(out);
        try (InputStream stream = Files.newInputStream(out.resolve("tables.xlsx"));
             XSSFWorkbook book = new XSSFWorkbook(stream)) {
            for (String name : List.of("Format", "LlmOutputs", "LlmBenchmark", "LlmRoots", "ModelPairs")) {
                List<String> lines = rows(out, name.toLowerCase(Locale.ROOT));
                assertEquals(1 + 21 * 4 * (name.equals("ModelPairs") ? 9 : 1), lines.size());
                assertEquals(lines.size(), book.getSheet(name).getPhysicalNumberOfRows());
                for (int i = 0; i < lines.size(); i++) {
                    String[] fields = lines.get(i).split("\t");
                    for (int j = 0; j < fields.length; j++) {
                        org.apache.poi.ss.usermodel.Cell cell = book.getSheet(name).getRow(i).getCell(j);
                        if (cell.getCellTypeEnum() == org.apache.poi.ss.usermodel.CellType.NUMERIC)
                            assertEquals(Double.parseDouble(fields[j]), cell.getNumericCellValue(), 1e-8);
                        else assertEquals(fields[j], cell.getStringCellValue());
                    }
                }
            }
        }
    }
}
