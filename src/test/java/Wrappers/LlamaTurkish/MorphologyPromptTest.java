package Wrappers.LlamaTurkish;

import MorphologicalAnalysis.FsmMorphologicalAnalyzer;
import MorphologicalAnalysis.FsmParseList;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static Wrappers.LlamaTurkish.LlamaTurkishWrapper.Status.*;
import static org.junit.Assert.*;

public class MorphologyPromptTest {
    private static JsonObject readJson(Path path) throws Exception {
        return JsonParser.parseString(new String(Files.readAllBytes(path),
                java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
    }

    @Test public void replaysArchivedSmokeResponsesAndChecksPublishedPrompts() throws Exception {
        Path archive = Paths.get("docs/llm");
        JsonObject prompts = readJson(archive.resolve("prompts.json"));
        assertEquals(MorphologyPrompt.SYSTEM, prompts.get("system").getAsString());
        for (MorphologyPrompt condition : MorphologyPrompt.values()) {
            assertEquals(condition.user("{{TOKEN}}"), prompts.get(condition.name()).getAsString());
        }
        Set<String> models = new HashSet<>();
        for (String alias : List.of("llama", "qwen", "aya")) {
            Path dir = archive.resolve("smoke").resolve(alias);
            JsonObject manifest = readJson(dir.resolve("manifest.json"));
            JsonObject request = manifest.getAsJsonObject("requestTemplate");
            String model = request.get("model").getAsString();
            models.add(model);
            assertFalse(manifest.get("dirty").getAsBoolean());
            assertEquals("FEW_A", manifest.get("condition").getAsString());
            LlamaTurkishWrapper client = new LlamaTurkishWrapper("http://127.0.0.1:11434", model, 5000, 180000);
            client.KeepAlive = "0";
            assertEquals(request, client.request("{{TOKEN}}"));
            JsonObject row = readJson(dir.resolve("predictions.jsonl"));
            assertEquals("çiçekler", row.get("token").getAsString());
            JsonObject saved = row.getAsJsonObject("prediction");
            String raw = saved.get("raw").getAsString();
            assertEquals(model, JsonParser.parseString(raw).getAsJsonObject().get("model").getAsString());
            LlamaTurkishWrapper.Prediction replay = LlamaTurkishWrapper.decode(raw);
            assertEquals(ANALYSIS, replay.status);
            assertEquals(replay.status.name(), saved.get("status").getAsString());
            assertEquals(replay.expression, saved.get("expression").getAsString());
            assertEquals(replay.root, saved.get("root").getAsString());
        }
        assertEquals(Set.of("llama3.1:8b", "qwen3:4b-instruct", "aya-expanse:8b"), models);
    }

    @Test public void pairedSetsShareOnlyTheirFirstExampleWithOneShot() {
        assertEquals("Token: ışık\nOutput:", MorphologyPrompt.ZERO.user("ışık"));
        Set<String> tokens = new HashSet<>();
        for (String set : new String[]{"A", "B", "C"}) {
            MorphologyPrompt one = MorphologyPrompt.valueOf("ONE_" + set);
            MorphologyPrompt few = MorphologyPrompt.valueOf("FEW_" + set);
            assertEquals(1, one.examples.size());
            assertEquals(7, few.examples.size());
            assertSame(one.examples.get(0), few.examples.get(0));
            for (MorphologyPrompt.Example example : few.examples) {
                assertTrue(tokens.add(example.token));
                assertTrue(few.user("ışık").contains("Token: " + example.token + "\nOutput: " + example.output()));
            }
        }
    }

    @Test public void checkDemonstrationNotationAgainstDilbaz() {
        FsmMorphologicalAnalyzer analyzer = new FsmMorphologicalAnalyzer(100);
        for (MorphologyPrompt prompt : MorphologyPrompt.values()) {
            if (prompt.examples.size() != 7) continue;
            for (MorphologyPrompt.Example example : prompt.examples) {
                FsmParseList parses = analyzer.morphologicalAnalysis(example.token);
                assertEquals(example.token, example.expression.isEmpty() ? 0 : 1, parses.size());
                if (parses.size() > 0) assertEquals(example.expression, parses.getFsmParse(0).toString());
            }
        }
    }

    private static LlamaTurkishWrapper.Prediction parse(String response) {
        JsonObject outer = new JsonObject();
        outer.addProperty("done", true);
        outer.addProperty("response", response);
        LlamaTurkishWrapper.Prediction result = LlamaTurkishWrapper.decode(outer.toString());
        assertEquals(outer.toString(), result.raw);
        return result;
    }

    @Test public void validatesFormatWithoutClaimingLinguisticCorrectness() {
        assertEquals(ABSTAINED, parse("{\"parsed\":false,\"expression\":\"\"}").status);
        assertEquals(INVALID_SCHEMA, parse("{\"parsed\":\"true\",\"expression\":\"ev+NOUN\"}").status);
        assertEquals(INVALID_SCHEMA, parse("{\"parsed\":true,\"parsed\":false,\"expression\":\"\"}").status);
        assertEquals(INVALID_JSON, parse("Here is the output: {}").status);
        assertEquals(INVALID_JSON, parse("[1,").status);
        assertEquals(INVALID_JSON, parse("{\"extra\":").status);
        assertEquals(INVALID_SCHEMA, parse("[1]").status);
        assertEquals(INVALID_EXPRESSION, parse("{\"parsed\":true,\"expression\":\"root+NOUN\"}").status);
        assertEquals(INVALID_EXPRESSION, parse("{\"parsed\":true,\"expression\":\"+NOUN\"}").status);
        assertEquals(TRUNCATED, LlamaTurkishWrapper.decode("{\"done_reason\":\"length\"}").status);
        assertEquals(API_ERROR, LlamaTurkishWrapper.decode("{\"error\":\"missing model\"}").status);
        LlamaTurkishWrapper.Prediction result = parse("{\"parsed\":true,\"expression\":\"IŞIK+NOUN+A3SG\"}");
        assertEquals(ANALYSIS, result.status);
        assertEquals("ışık", result.root);
    }
}
