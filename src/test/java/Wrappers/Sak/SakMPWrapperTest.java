package Wrappers.Sak;

import Wrappers.AnalyzerOutputException;
import Wrappers.WordAnalyses;
import com.google.gson.Gson;
import org.junit.Test;

import java.util.List;

import static Wrappers.AnalyzerOutputException.Kind.*;
import static org.junit.Assert.*;

public class SakMPWrapperTest {
    private final Gson json = new Gson();

    @Test public void preservesUtf8StemsWeightsAndRepeatedOccurrences() {
        String first = "('\\xc4\\xb0stanbul[Noun]+[Prop]', 7.07421875)";
        String second = "(\"\\xc4\\xb0stanbul[Noun]+'[Apos]\", 1.5e-06)";
        String reply = json.toJson(List.of(List.of("İstanbul", List.of(List.of(first, "İstanbul"),
                List.of(second, "İstanbul"))), List.of("İstanbul", List.of())));
        WordAnalyses[] rows = SakMPWrapper.decode(reply, List.of("İstanbul", "İstanbul"));
        assertEquals("İstanbul", rows[0].Parses[0].Root);
        assertEquals("İstanbul\n" + first + "\n" + second + "\n\n", rows[0].RawExpression);
        assertEquals(WordAnalyses.Status.EMPTY, rows[1].status());
        assertEquals("İstanbul\n\n", rows[1].RawExpression);
    }

    @Test public void incompleteOrInvalidBatchesCannotBeScored() {
        List<String> one = List.of("ev");
        assertEquals(MISSING_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> SakMPWrapper.decode("[]", one)).kind);
        for (String bad : List.of("[[\"su\",[]]]", "[[\"ev\",[]],[\"ev\",[]]]")) {
            assertEquals(MISALIGNED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                    () -> SakMPWrapper.decode(bad, one)).kind);
        }
        for (String bad : List.of("bad", "null", "[[\"ev\",null]]", "[[\"ev\",[]]] []",
                "[[\"ev\",[[\"('ev[Noun]', NaN)\",\"ev\"]]]]", "[[\"ev\",[[\"('ev[Noun]', 1.0)\",\"\"]]]]",
                "[[\"ev\",[[\"fakeparse1\",\"ev\"]]]]", "[[\"ev\",[[\"('ev[Noun], 1.0)\",\"ev\"]]]]")) {
            assertEquals(MALFORMED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                    () -> SakMPWrapper.decode(bad, one)).kind);
        }
    }
}
