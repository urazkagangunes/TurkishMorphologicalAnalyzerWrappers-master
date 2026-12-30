package Wrappers.ITU;

import Wrappers.AnalyzerOutputException;
import Wrappers.WordAnalyses;
import org.junit.Test;
import static org.junit.Assert.*;
import static Wrappers.AnalyzerOutputException.Kind.*;
import static Wrappers.ITU.ITUWebWrapper.*;

public class ITUOutputTest {
    private String page(String text) {
        return "<textarea>input</textarea><textarea>\r\n" + text + "\r\n</textarea>";
    }

    @Test public void explicitUnknownDoesNotProduceACandidate() {
        for (String marker : new String[]{"abcler+?", "+?"}) {
            WordAnalyses row = parse("abcler", output("abcler", page("abcler " + marker)));
            assertEquals(WordAnalyses.Status.UNKNOWN, row.status());
            assertEquals(marker, row.RawExpression);
            assertEquals(0, row.Parses.length);
        }
        WordAnalyses row = parse("gölü", output("gölü", page("gölü  göl+Noun+Acc\tgöl+Noun+P3sg")));
        assertEquals(2, row.Parses.length);
        assertEquals("göl", row.Parses[1].Root);
    }

    @Test public void invalidPageAndMixedUnknownStopTheBatch() {
        assertEquals(MISSING_OUTPUT, assertThrows(AnalyzerOutputException.class, () -> output("ev", page(""))).kind);
        assertEquals(MISALIGNED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> output("ev", page("su su+Noun"))).kind);
        for (String bad : new String[]{"<html>error</html>", page("ev ev+Noun\nev ev+Noun")}) {
            assertEquals(MALFORMED_OUTPUT, assertThrows(AnalyzerOutputException.class, () -> output("ev", bad)).kind);
        }
        for (String bad : new String[]{"ev+? ev+Noun", "su+?", "ev", "ev++Noun"}) {
            assertEquals(MALFORMED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                    () -> parse("ev", output("ev", page("ev " + bad)))).kind);
        }
    }
}
