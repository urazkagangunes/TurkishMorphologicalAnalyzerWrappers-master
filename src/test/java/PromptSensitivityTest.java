import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Tests.ReviewTables;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.JsonObject;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static Wrappers.LlamaTurkish.MorphologyPrompt.*;
import static org.junit.Assert.*;

/** Synthetic archived responses only. No inference or Ollama metadata calls. */
public class PromptSensitivityTest {
    private static final String MODEL = "llama3.1:8b";
    private static final String SKIP = "{\"parsed\":false,\"expression\":\"\"}";
    private static final String NAME = answer("aada"), MATCH = answer("ahenk"), OTHER = answer("cenk");
    private static final String[] BASE = {NAME, SKIP, MATCH, answer("cengi")};
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private static List<Input> inputs;

    @BeforeClass public static void load() throws Exception {
        List<Input> all = new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs();
        inputs = List.of(all.get(0), all.get(1), all.get(all.size()-26), all.get(all.size()-25));
        assertEquals("ahengi", inputs.get(2).token);
        assertEquals("cengi", inputs.get(3).token);
    }

    private static String answer(String root) {
        return "{\"parsed\":true,\"expression\":\"" + root + "+NOUN\"}";
    }

    private BenchmarkRun replay(String model, MorphologyPrompt condition, String digest, List<Input> cases,
                                String... responses) throws Exception {
        Path dir = temp.newFolder().toPath();
        JsonObject meta = new JsonObject();
        meta.addProperty("mode", "benchmark");
        meta.addProperty("expected", cases.size());
        meta.addProperty("sha256", MainExcelLlamaParseOnly.benchmarkHash());
        meta.addProperty("digest", digest);
        meta.addProperty("condition", condition.name());
        meta.add("requestTemplate", new LlamaTurkishWrapper(model, condition).request("{{TOKEN}}"));
        Files.write(dir.resolve("manifest.json"), List.of(meta.toString()));
        try (BufferedWriter writer = Files.newBufferedWriter(dir.resolve("predictions.jsonl"))) {
            for (int i = 0; i < cases.size(); i++) {
                JsonObject outer = new JsonObject();
                outer.addProperty("model", model);
                outer.addProperty("done", true);
                outer.addProperty("response", responses[i]);
                writer.write(BenchmarkRun.JSON.toJson(Map.of("id", cases.get(i).id, "token", cases.get(i).token,
                        "prediction", LlamaTurkishWrapper.decode(outer.toString()))));
                writer.newLine();
            }
        }
        return BenchmarkRun.replay(dir, cases);
    }

    private BenchmarkRun run(MorphologyPrompt condition, String... responses) throws Exception {
        return replay(MODEL, condition, "fixed", inputs, responses);
    }

    private static List<String> rows(Path out, String file) throws IOException {
        List<String> rows = Files.readAllLines(out.resolve(file + ".tsv"));
        int width = rows.get(0).split("\t", -1).length;
        for (String row : rows) assertEquals(row, width, row.split("\t", -1).length);
        return rows;
    }

    @Test public void sameRatesCanHideDifferentHitsAndFormatChanges() throws Exception {
        BenchmarkRun zero = run(ZERO, BASE);
        BenchmarkRun a = run(ONE_A, BASE);
        BenchmarkRun b = run(ONE_B, "{", SKIP, MATCH, SKIP);
        BenchmarkRun c = run(ONE_C, NAME, "[]", answer("ahengi"), OTHER);
        BenchmarkRun fa = run(FEW_A, SKIP, NAME, MATCH, OTHER);
        BenchmarkRun fb = run(FEW_B, NAME, NAME, MATCH, OTHER);
        BenchmarkRun fc = run(FEW_C, NAME, NAME, MATCH, OTHER);
        ReviewTables comparison = BenchmarkRun.tables(List.of(c, fa, b, zero, fc, a, fb));
        Path out = temp.newFolder().toPath();
        comparison.export(out);
        comparison.export(out);
        List<String> sensitivity = rows(out, "sensitivity");
        String prefix = MODEL + "\tONE\tALL\t";
        assertTrue(sensitivity.contains(prefix + "COVERAGE\t4\t3\t3\t1\t3\t75.0\t75.0\t25.0\t75.0\t58.3333"
                + "\t23.5702\t25.0\t75.0\t50.0\t1\t1\t2\t50.0"));
        assertTrue(sensitivity.contains(prefix + "BARE_FORM\t2\t1\t1\t1\t1\t50.0\t50.0\t50.0\t50.0"
                + "\t50.0\t0.0\t50.0\t50.0\t0.0\t0\t0\t2\t100.0"));
        assertTrue(sensitivity.stream().anyMatch(r -> r.startsWith(MODEL + "\tONE\tIS_OA\tBARE_FORM\t0\tNA\tNA")));
        assertTrue(sensitivity.stream().anyMatch(r -> r.startsWith(prefix + "COMPLETE_JSON\t4\t4\t4\t3\t4\t")));
        assertTrue(sensitivity.stream().anyMatch(r -> r.startsWith(prefix + "SCHEMA_OK\t4\t4\t4\t3\t3\t")));
        assertTrue(sensitivity.stream().anyMatch(r -> r.startsWith(prefix + "ABSTAINED\t4\t1\t1\t2\t0\t")));
        assertTrue(rows(out, "promptmacro").stream().anyMatch(r -> r.startsWith(prefix + "BARE_FORM\t1\t50.0")));
        List<String> paired = rows(out, "pairedchanges");
        assertEquals(1 + 15 * 4 * 6, paired.size());
        assertTrue(paired.contains(MODEL + "\tZERO\tFEW_A\tALL\tCOVERAGE\t4\t2\t0\t1\t1\t0\t0.0"));
        assertTrue(paired.contains(MODEL + "\tZERO\tFEW_A\tALL\tBENCHMARK\t4\t1\t0\t2\t1\t1\t25.0"));
        assertTrue(paired.contains(MODEL + "\tONE_A\tONE_C\tWITHOUT_IS_OA\tBARE_FORM\t2\t0\t0\t1\t1\t0\t0.0"));
        assertTrue(rows(out, "nameeffect").contains(MODEL + "\tZERO\tFEW_A\tCOVERAGE\t4\t2\t2\t0\t0\t0\t0.0\t0.0\t0.0\tNA\tfalse"));
        List<String> cases = rows(out, "promptcases");
        assertEquals(5, cases.size());
        assertTrue(cases.get(3).startsWith(MODEL + "\tIS_KG:1\tIS_KG\tahengi\tahenk\tALL_PASS\tMIXED\tMIXED\t"));
        assertTrue(cases.get(1).contains("\tINVALID_JSON\tNA\t0\t0\tNA"));
        assertTrue(cases.get(2).contains("\tINVALID_SCHEMA\tNA\t0\t0\tNA"));
        try (InputStream stream = Files.newInputStream(out.resolve("tables.xlsx"));
             XSSFWorkbook book = new XSSFWorkbook(stream)) {
            for (String name : List.of("PromptSets", "Sensitivity", "PromptMacro", "PairedChanges", "NameEffect", "PromptCases")) {
                Sheet sheet = book.getSheet(name);
                List<String> lines = rows(out, name.toLowerCase(Locale.ROOT));
                assertEquals(lines.size(), sheet.getPhysicalNumberOfRows());
                for (int i = 0; i < lines.size(); i++) {
                    String[] values = lines.get(i).split("\t");
                    for (int j = 0; j < values.length; j++) {
                        org.apache.poi.ss.usermodel.Cell cell = sheet.getRow(i).getCell(j);
                        if (cell.getCellTypeEnum() == org.apache.poi.ss.usermodel.CellType.NUMERIC)
                            assertEquals(Double.parseDouble(values[j]), cell.getNumericCellValue(), 0);
                        else assertEquals(values[j], cell.getStringCellValue());
                    }
                }
            }
        }
    }

    @Test public void excludingNamesCanReverseTheDirectionOfTheDifference() throws Exception {
        BenchmarkRun zero = run(ZERO, NAME, NAME, MATCH, SKIP);
        BenchmarkRun few = run(FEW_A, SKIP, SKIP, MATCH, OTHER);
        Path out = temp.newFolder().toPath();
        BenchmarkRun.tables(List.of(few, zero)).export(out);
        assertTrue(rows(out, "nameeffect").contains(MODEL + "\tZERO\tFEW_A\tCOVERAGE\t4\t2\t2\t-1\t-2\t1\t-25.0\t-100.0\t50.0\t200.0\ttrue"));
    }

    @Test public void missingSetsCannotBeFilledFromOtherModelsOrZero() throws Exception {
        BenchmarkRun a = run(ONE_A, BASE), b = run(ONE_B, BASE);
        BenchmarkRun other = replay("aya-expanse:8b", ONE_C, "aya", inputs, BASE);
        Path out = temp.newFolder().toPath();
        BenchmarkRun.tables(List.of(a, b, other)).export(out);
        assertFalse(Files.exists(out.resolve("sensitivity.tsv")));
        assertTrue(rows(out, "promptsets").contains(MODEL + "\tONE\tfalse\tINCOMPLETE\tONE_C\tRECORDED"));
        assertEquals(1 + 4*6, rows(out, "pairedchanges").size());
        assertEquals(5, rows(out, "promptcases").size());
        Path noZero = temp.newFolder().toPath();
        BenchmarkRun.tables(List.of(a, b, run(ONE_C, BASE))).export(noZero);
        assertTrue(rows(noZero, "sensitivity").stream().anyMatch(row -> row.startsWith(
                MODEL + "\tONE\tALL\tCOVERAGE\t4\tNA\t3\t3\t3\tNA\t75.0")));
    }

    @Test public void conflictingModelsCasesAndDuplicatesAreRejected() throws Exception {
        BenchmarkRun a = run(ONE_A, BASE);
        BenchmarkRun changed = replay(MODEL, ONE_B, "changed", inputs, BASE);
        List<Input> reordered = new ArrayList<>(inputs);
        Collections.swap(reordered, 0, 1);
        BenchmarkRun wrong = replay(MODEL, ONE_B, "fixed", reordered, BASE);
        assertThrows(IOException.class, () -> BenchmarkRun.tables(List.of(a, changed)));
        assertThrows(IOException.class, () -> BenchmarkRun.tables(List.of(a, wrong)));
        assertThrows(IOException.class, () -> BenchmarkRun.tables(List.of(a, a)));
    }
}
