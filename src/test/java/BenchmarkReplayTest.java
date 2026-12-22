import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

public class BenchmarkReplayTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();
    private static final Gson JSON = new Gson();
    private static final String SHA = "078219114218a55cafe091eba7d07c1d2b6dbb40ca1faa0ee884a2089c45dd30";

    private static String record(Input input, String token, String response) {
        JsonObject outer = new JsonObject();
        outer.addProperty("done", true);
        outer.addProperty("response", response);
        return JSON.toJson(Map.of("id", input.id, "token", token,
                "prediction", LlamaTurkishWrapper.decode(outer.toString())));
    }

    @Test public void checksEveryPhysicalRowAndRejectsPartialOrAlteredLogsOffline() throws Exception {
        Path dir = temp.getRoot().toPath();
        Path log = dir.resolve("predictions.jsonl");
        Path out = dir.resolve("out.tsv");
        List<Input> inputs = new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs();
        LlamaTurkishWrapper wrapper = new LlamaTurkishWrapper("llama3.1:8b", MorphologyPrompt.ZERO);
        String meta = JSON.toJson(Map.of("mode", "benchmark", "expected", inputs.size(), "sha256", SHA,
                "requestTemplate", wrapper.request("{{TOKEN}}"), "condition", "ZERO"));
        Files.write(dir.resolve("manifest.json"), List.of(meta));
        Input first = inputs.get(0);
        String abstain = "{\"parsed\":false,\"expression\":\"\"}";
        String row = record(first, first.token, abstain);
        for (List<String> bad : List.of(List.of(row), List.of(row, row),
                List.of(record(first, "changed", abstain)), List.of(row.replace("ABSTAINED", "ANALYSIS")))) {
            Files.write(log, bad);
            assertThrows(IOException.class, () -> MainExcelLlamaParseOnly.score(dir, out, inputs));
            assertFalse(Files.exists(out));
        }

        // Synthetic responses exercise all IDs and denominators, without model inference.
        try (BufferedWriter writer = Files.newBufferedWriter(log)) {
            for (Input input : inputs) {
                String content = input.id.equals("IS_KG:1") ? "{\"parsed\":true,\"expression\":\"ahenk+NOUN\"}"
                        : input.id.equals("IS_KG:2") ? "{" : abstain;
                writer.write(record(input, input.token, content));
                writer.newLine();
            }
        }
        MainExcelLlamaParseOnly.main(new String[]{"--score", dir.toString(), out.toString()});
        List<String> lines = Files.readAllLines(out);
        assertEquals(17, lines.size());
        assertEquals("llama3.1:8b/ZERO\tALL\t28900\t1\t0.0035\t0\t1\t0.0035\t8239\t1\t1\t0.0121\t1\t0.0121\t100.0\t100.0",
                lines.get(15));
        assertTrue(lines.get(16).startsWith("llama3.1:8b/ZERO\tWITHOUT_IS_OA\t9840\t"));
        assertThrows(java.nio.file.FileAlreadyExistsException.class, () -> MainExcelLlamaParseOnly.score(dir, out, inputs));

        // Only local synthetic records. Exercise the actual comparison command on all 14 groups.
        Path other = temp.newFolder().toPath();
        Files.write(other.resolve("manifest.json"), List.of(JSON.toJson(Map.of("mode", "benchmark",
                "expected", inputs.size(), "sha256", SHA, "analyzer", "synthetic"))));
        try (BufferedWriter writer = Files.newBufferedWriter(other.resolve("predictions.jsonl"))) {
            for (Input input : inputs) {
                writer.write(JSON.toJson(Map.of("id", input.id, "token", input.token, "parses", List.of())));
                writer.newLine();
            }
        }
        Path comparison = temp.getRoot().toPath().resolve("comparison");
        MainExcelLlamaParseOnly.main(new String[]{"--tables", comparison.toString(), dir.toString(), other.toString()});
        assertEquals(29, Files.readAllLines(comparison.resolve("examples.tsv")).size());
        assertTrue(Files.readAllLines(comparison.resolve("averages.tsv")).contains(
                "llama3.1:8b/ZERO\tALL\tFIRST\t1\t8239\t0.0121\t11\t14\t0.3497"));
        assertTrue(Files.readAllLines(comparison.resolve("rankings.tsv")).contains(
                "COVERAGE\tALL\tmicro\t2\tsynthetic\t0.0"));
        assertTrue(Files.readAllLines(comparison.resolve("propernames.tsv")).contains(
                "synthetic\tCOVERAGE\t0\t28900\t0.0\t0\t19060\t0.0\t0\t9840\t0.0"));
    }
}
