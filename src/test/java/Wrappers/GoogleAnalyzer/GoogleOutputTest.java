package Wrappers.GoogleAnalyzer;

import Wrappers.AnalyzerOutputException;
import Wrappers.WordAnalyses;
import java.io.*;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
import static Wrappers.AnalyzerOutputException.Kind.*;
import static Wrappers.GoogleAnalyzer.GoogleAnalyzerWrapper.*;

public class GoogleOutputTest {
    private BufferedReader input(String s) { return new BufferedReader(new StringReader(s)); }

    @Test public void orderedRowsKeepRepeatedOccurrencesAndExplicitEmptyLists() throws Exception {
        WordAnalyses[] rows = readChecked(input("[\"göl\",[]]\n[\"göl\",[\"(göl[NN]+[Case=Nom])+[Proper=False]\",\"göl[NN]\"]]\n"),
                List.of("göl", "göl"));
        assertEquals(WordAnalyses.Status.EMPTY, rows[0].status());
        assertEquals("[\"göl\",[]]", rows[0].RawExpression);
        assertEquals(2, rows[1].Parses.length);
        assertEquals("göl", rows[1].Parses[0].Root);
    }

    @Test public void incompleteOrInvalidOutputCannotTurnIntoEmptyOrSuccess() {
        List<String> words = List.of("ev");
        for (String bad : List.of("not JSON", "['ev',[]]", "[\"ev\",null]", "[\"ev\",[3]]", "[\"ev\",[\"ev\"]]",
                "[\"ev\",[\"ev[NN]+[broken\"]]", "[\"ev\",[\"+?\"]]", "[\"ev\",[]] extra")) {
            assertEquals(MALFORMED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                    () -> readChecked(input(bad), words)).kind);
        }
        assertEquals(MISSING_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> readChecked(input(""), words)).kind);
        for (String bad : List.of("[\"su\",[]]", "[\"ev\",[]]\n[\"ev\",[]]")) {
            assertEquals(MISALIGNED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                    () -> readChecked(input(bad), words)).kind);
        }
    }

    @Test public void legacyUnorderedRowsMustAccountForAllKeys() throws Exception {
        List<String> words = List.of("ev", "su");
        WordAnalyses[] rows = readLegacy(input("su su[NN]\nev ev[NN]"), words);
        assertEquals("ev", rows[0].Parses[0].Root);
        assertEquals(MISSING_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> readLegacy(input("su su[NN]\n"), words)).kind);
        assertEquals(MALFORMED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> readLegacy(input("ev\n"), words)).kind);
        assertEquals(MISALIGNED_OUTPUT, assertThrows(AnalyzerOutputException.class,
                () -> readLegacy(input("yol yol[NN]\n"), words)).kind);
    }
}
