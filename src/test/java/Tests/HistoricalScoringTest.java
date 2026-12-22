package Tests;

import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.Test;

import java.io.FileInputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.*;

/** Archived workbooks kept only the first expression. No inference or reconstruction of later candidates. */
public class HistoricalScoringTest {
    private static final String PATH = "Resources/Tests/";

    @Test public void replayFirstExpressionsOnTheSameHistoricalRows() throws Exception {
        Map<String, TestCase> cases = new HashMap<>();
        for (LlamaParseOnlyRunner.Input input : new LlamaParseOnlyRunner(PATH + "cases3.xlsx").loadInputs()) {
            if (input.id.endsWith(":1")) continue; // The archived reader skipped these rows.
            String key = input.CategoryID + ":" + input.getCaseName();
            assertNull(key, cases.put(key, input));
        }
        assertEquals(28886, cases.size());
        String batch = "llama-parse-only-batch-2026";
        check(cases, List.of(batch, batch + "-2", batch + "-3", batch + "-4"), 19691, 7879, 1146);
        check(cases, List.of("llama-parse-one-shot-2026-1"), 16436, 7960, 1195);
        check(cases, List.of("llama-parse-few-shot-2026-1"), 23843, 8197, 1541);
    }

    private static void check(Map<String, TestCase> cases, List<String> files,
                              int covered, int pairedCovered, int hits) throws Exception {
        Map<String, List<String>> expressions = new HashMap<>();
        for (String file : files) {
            try (FileInputStream stream = new FileInputStream(PATH + file + ".xlsx");
                 XSSFWorkbook book = new XSSFWorkbook(stream)) {
                for (Sheet sheet : book) {
                    String category = sheet.getSheetName();
                    if (category.equals("Summary")) continue;
                    assertEquals("LlamaTurkish Expr", sheet.getRow(0).getCell(2).getStringCellValue());
                    assertEquals("Dilbaz Expr", sheet.getRow(0).getCell(4).getStringCellValue());
                    for (Row row : sheet) {
                        if (row.getRowNum() == 0) continue;
                        String key = category + ":" + row.getCell(0).getStringCellValue().trim();
                        List<String> pair = List.of(expression(row, 2), expression(row, 4));
                        // IS_UU occurs in multiple zero-shot batches. Reject conflicting copies.
                        List<String> previous = expressions.putIfAbsent(key, pair);
                        if (previous != null) assertEquals(key, previous, pair);
                    }
                }
            }
        }
        assertEquals(cases.keySet(), expressions.keySet());
        int[] llama = new int[4];
        int[] dilbaz = new int[4];
        for (Map.Entry<String, List<String>> row : expressions.entrySet()) {
            TestCase input = cases.get(row.getKey());
            count(input, row.getValue().get(0), llama);
            count(input, row.getValue().get(1), dilbaz);
        }
        assertArrayEquals(new int[]{covered, 8228, pairedCovered, hits}, llama);
        assertArrayEquals(new int[]{27886, 8228, 7419, 5737}, dilbaz);
    }

    private static String expression(Row row, int column) {
        String text = row.getCell(column) == null ? "" : row.getCell(column).getStringCellValue().trim();
        assertEquals(!text.isEmpty(), row.getCell(column - 1).getBooleanCellValue());
        if (!text.isEmpty()) assertTrue(text.contains("+"));
        return text;
    }

    private static void count(TestCase input, String text, int[] totals) {
        WordParse[] parses = text.isEmpty() ? new WordParse[0] :
                new WordParse[]{new WordParse(text, text.substring(0, text.indexOf('+')))};
        BenchmarkScore score = BenchmarkScore.evaluate(input, new WordAnalyses(BenchmarkScore.token(input), parses));
        if (score.candidates > 0) totals[0]++;
        if (score.hasReference) {
            totals[1]++;
            if (score.candidates > 0) totals[2]++;
            if (score.firstMatch) totals[3]++;
        }
    }
}
