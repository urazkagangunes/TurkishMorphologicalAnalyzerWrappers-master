import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.*;
import java.nio.file.*;
import java.util.*;

import static org.junit.Assert.*;

/** The published design can be rebuilt and checked without an Ollama installation. */
public class LlmPlanTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void offlineExportMatchesAllPublishedConditions() throws Exception {
        Path out = temp.getRoot().toPath().resolve("offline");
        MainExcelLlamaParseOnly.main(new String[]{"--llm-plan", out.toString()});
        LlmPlan plan = new LlmPlan(28900);
        plan.verifyFile(LlmPlan.PUBLISHED);
        plan.verifyFile(out.resolve("llm-plan.json"));
        List<String> rows = Files.readAllLines(out.resolve("llmplan.tsv"));
        assertEquals(Files.readAllLines(LlmPlan.PUBLISHED.resolveSibling("llmplan.tsv")), rows);
        assertEquals(22, rows.size());
        JsonObject design = JsonParser.parseString(plan.json()).getAsJsonObject();
        assertEquals(606900, design.get("initial_requests").getAsInt());
        assertEquals(3, design.getAsJsonObject("model_digests").size());
        assertEquals(21, design.getAsJsonObject("request_sha256").size());
        Set<String> expected = new LinkedHashSet<>();
        for (String alias : List.of("llama", "qwen", "aya")) {
            for (MorphologyPrompt prompt : MorphologyPrompt.values()) expected.add(alias + "/" + prompt);
        }
        assertEquals(21, expected.size());
        assertEquals(new ArrayList<>(expected), Arrays.asList(plan.specs()));
        for (Path file : List.of(out.resolve("tables.xlsx"), LlmPlan.PUBLISHED.resolveSibling("tables.xlsx"))) {
            try (InputStream stream = Files.newInputStream(file); XSSFWorkbook book = new XSSFWorkbook(stream)) {
                var sheet = book.getSheet("LlmPlan");
                assertEquals(rows.size(), sheet.getPhysicalNumberOfRows());
                for (int i = 1; i < rows.size(); i++) {
                    String[] fields = rows.get(i).split("\t");
                    assertEquals(plan.specs()[i - 1], fields[1]);
                    assertEquals(fields[3].equals("ZERO") ? "0" : fields[3].startsWith("ONE_") ? "1" : "7", fields[4]);
                    assertEquals("28900", fields[5]);
                    for (int j = 0; j < fields.length; j++) {
                        var cell = sheet.getRow(i).getCell(j);
                        if (j == 0 || j == 4 || j == 5) {
                            assertEquals(Integer.parseInt(fields[j]), cell.getNumericCellValue(), 0);
                        } else assertEquals(fields[j], cell.getStringCellValue());
                    }
                }
            }
        }
    }

    @Test public void mismatchedDesignOrRunIsRejected() throws Exception {
        assertThrows(IOException.class, () -> new LlmPlan(28886));
        LlmPlan plan = new LlmPlan(28900);
        Path changed = temp.newFile().toPath();
        Files.write(changed, List.of(plan.json().replace("606900", "606899")));
        assertThrows(IOException.class, () -> plan.verifyFile(changed));
        JsonObject design = JsonParser.parseString(plan.json()).getAsJsonObject();
        for (String spec : plan.specs()) {
            String[] parts = spec.split("/");
            String tag = MainExcelLlamaParseOnly.MODELS.get(parts[0]);
            JsonObject meta = new JsonObject();
            meta.add("sha256", design.get("sha256"));
            meta.add("digest", design.getAsJsonObject("model_digests").get(tag));
            meta.addProperty("expected", 28900);
            meta.addProperty("condition", parts[1]);
            meta.addProperty("retries", 0);
            meta.add("requestTemplate", new LlamaTurkishWrapper(tag, MorphologyPrompt.valueOf(parts[1]))
                    .request("{{TOKEN}}"));
            plan.verifyRun(parts[0], parts[1], JsonParser.parseString(meta.toString()).getAsJsonObject());
            for (String key : List.of("digest", "sha256", "expected", "condition", "retries")) {
                JsonObject altered = meta.deepCopy();
                altered.addProperty(key, "changed");
                assertThrows(IOException.class, () -> plan.verifyRun(parts[0], parts[1], altered));
            }
            meta.getAsJsonObject("requestTemplate").getAsJsonObject("options").addProperty("seed", 99);
            assertThrows(IOException.class, () -> plan.verifyRun(parts[0], parts[1], meta));
        }
    }

    @Test public void offlineReplayDoesNotFillMissingLogs() throws Exception {
        Path root = temp.newFolder().toPath(), out = root.resolve("report");
        assertThrows(IOException.class, () -> MainExcelLlamaParseOnly.main(
                new String[]{"--llm-tables", root.toString(), out.toString()}));
        assertFalse(Files.exists(out));
        assertFalse(Files.exists(root.resolve("llama-ZERO")));
    }
}
