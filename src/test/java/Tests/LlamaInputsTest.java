package Tests;

import Wrappers.LlamaTurkish.MorphologyPrompt;
import org.junit.Test;

import java.text.Normalizer;
import java.util.*;

import static org.junit.Assert.*;

public class LlamaInputsTest {
    private static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.forLanguageTag("tr-TR"));
    }

    @Test public void includesFirstRowsAndSeparatesAllDemonstrations() throws Exception {
        List<LlamaParseOnlyRunner.Input> inputs =
                new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs();
        Map<String, Integer> counts = new LinkedHashMap<>();
        Map<String, String> tokens = new HashMap<>();
        Set<String> excelRows = new HashSet<>();
        int paired = 0;
        SortedSet<String> cells = new TreeSet<>();
        for (LlamaParseOnlyRunner.Input input : inputs) {
            assertNull(input.id, tokens.put(input.id, input.token));
            assertTrue(input.id, excelRows.add(input.CategoryID + ":" + input.getCaseName()));
            if (BenchmarkScore.hasReference(input.CategoryID)) {
                paired++;
                assertEquals(input.Column2, input.token);
            } else {
                assertEquals(input.Column1, input.token);
            }
            counts.merge(input.CategoryID, 1, Integer::sum);
            cells.add(normalize(input.Column1));
            cells.add(normalize(input.Column2));
        }
        assertEquals(28900, tokens.size());
        assertEquals(8239, paired);
        assertEquals(List.of(19060, 347, 10, 1186, 201, 415, 38, 5970, 90, 1367, 2, 176, 12, 26),
                new ArrayList<>(counts.values()));
        for (String sheet : LlamaParseOnlyRunner.CATEGORIES) assertTrue(tokens.containsKey(sheet + ":1"));
        assertEquals("Aada", tokens.get("IS_OA:1"));
        assertEquals("diyor", tokens.get("F_GUDO:1"));
        assertEquals("ahengi", tokens.get("IS_KG:1"));

        Set<String> roots = new HashSet<>();
        for (MorphologyPrompt prompt : MorphologyPrompt.values()) {
            if (prompt.examples.size() != 7) continue;
            for (MorphologyPrompt.Example demo : prompt.examples) {
                String root = normalize(demo.expression.isEmpty() ? demo.token : demo.expression.split("\\+")[0]);
                assertTrue(root, roots.add(root));
                assertFalse(demo.token, cells.contains(normalize(demo.token)));
                // All selected forms retain their entire stem. Reject even a shared stem prefix.
                assertTrue(demo.token, normalize(demo.token).startsWith(root));
                assertTrue(root, cells.tailSet(root).stream().noneMatch(s -> s.startsWith(root)));
            }
        }
        assertEquals(21, roots.size());
    }
}
