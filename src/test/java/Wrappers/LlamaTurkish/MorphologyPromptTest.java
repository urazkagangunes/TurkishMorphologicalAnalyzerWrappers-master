package Wrappers.LlamaTurkish;

import MorphologicalAnalysis.FsmMorphologicalAnalyzer;
import MorphologicalAnalysis.FsmParseList;
import com.google.gson.JsonObject;
import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

import static Wrappers.LlamaTurkish.LlamaTurkishWrapper.Status.*;
import static org.junit.Assert.*;

public class MorphologyPromptTest {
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
        assertEquals(INVALID_EXPRESSION, parse("{\"parsed\":true,\"expression\":\"root+NOUN\"}").status);
        assertEquals(INVALID_EXPRESSION, parse("{\"parsed\":true,\"expression\":\"+NOUN\"}").status);
        assertEquals(TRUNCATED, LlamaTurkishWrapper.decode("{\"done_reason\":\"length\"}").status);
        assertEquals(API_ERROR, LlamaTurkishWrapper.decode("{\"error\":\"missing model\"}").status);
        LlamaTurkishWrapper.Prediction result = parse("{\"parsed\":true,\"expression\":\"IŞIK+NOUN+A3SG\"}");
        assertEquals(ANALYSIS, result.status);
        assertEquals("ışık", result.root);
    }
}
