package Tests;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.common.collect.Table;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

import static org.junit.Assert.*;

public class BenchmarkScoreTest {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    private static final TestCase PAIRED = new TestCase("çelenk", "çelengi", "IS_KG");

    private static WordParse candidate(String root) {
        return new WordParse(root + "+NOUN", root);
    }

    private static BenchmarkScore score(TestCase input, WordParse... parses) {
        return BenchmarkScore.evaluate(input, new WordAnalyses(BenchmarkScore.token(input), parses));
    }

    @Test public void firstAndAnyAreDistinctAndUseTheSameRuleForBothFamilies() {
        BenchmarkScore two = score(PAIRED, candidate("çelengi"), candidate("çelenk"));
        assertEquals(2, two.candidates);
        assertFalse(two.firstMatch);
        assertTrue(two.anyMatch);
        assertTrue(two.benchmarkPass);
        BenchmarkScore wrong = score(PAIRED, candidate("çelengi"));
        assertEquals(1, wrong.candidates);
        assertFalse(wrong.anyMatch);
        assertFalse(wrong.benchmarkPass);
        String raw = "{\"done\":true,\"response\":\"{\\\"parsed\\\":true,\\\"expression\\\":\\\"çelenk+NOUN\\\"}\"}";
        WordAnalyses analysis = LlamaTurkishWrapper.decode(raw).asAnalysis("çelengi");
        BenchmarkScore llm = BenchmarkScore.evaluate(PAIRED, analysis);
        BenchmarkScore classical = score(PAIRED, candidate("çelenk"));
        assertTrue(llm.firstMatch);
        assertEquals(classical.firstMatch, llm.firstMatch);
        assertEquals(classical.anyMatch, llm.anyMatch);
        assertEquals(classical.benchmarkPass, llm.benchmarkPass);
    }

    @Test public void legacyToleranceAndNormalizedBareFormsAreIndependent() {
        TestCase compound = new TestCase("geceyarısı", "geceyarıları", "IS_BI_SI");
        BenchmarkScore shortened = score(compound, candidate("geceyarı"));
        assertTrue(shortened.benchmarkPass);
        assertFalse(shortened.anyMatch);
        assertTrue(score(compound, candidate("geceyarısı")).firstMatch);
        assertFalse(score(PAIRED, candidate("çele")).benchmarkPass);
        BenchmarkScore folded = score(new TestCase("ışık", "ışığı", "IS_KG"), candidate(" IS\u0327IK "));
        assertTrue(folded.firstMatch);
        assertFalse(folded.benchmarkPass);
        assertFalse(score(PAIRED, candidate("celenk")).anyMatch);
        assertThrows(IllegalArgumentException.class, () -> score(new TestCase("", "x", "IS_SD")));
        assertThrows(IllegalArgumentException.class, () -> BenchmarkScore.hasReference("UNKNOWN"));
    }

    @Test public void missingAndMalformedOutputsStayInTheDenominator() {
        BenchmarkReport report = new BenchmarkReport();
        for (String group : List.of("IS_OA", "IS_BILES", "IS_CA")) {
            TestCase input = new TestCase("örnek", "", group);
            BenchmarkScore result = score(input, candidate("x"));
            assertFalse(result.hasReference);
            assertTrue(result.benchmarkPass);
            report.add(group, result);
        }
        report.add("IS_KG", score(PAIRED, candidate("çelengi"), candidate("çelenk")));
        report.add("IS_KG", score(PAIRED, candidate("çelenk")));
        report.add("IS_KG", BenchmarkScore.evaluate(PAIRED, null));
        report.add("IS_KG", score(PAIRED, null, new WordParse(" ")));
        assertEquals(0, score(PAIRED, (WordParse[]) null).candidates);
        assertFalse(score(PAIRED, null, candidate("çelenk")).firstMatch);
        List<List<Object>> rows = report.rows("test");
        assertEquals("NA", rows.get(0).get(BenchmarkReport.HEADER.indexOf("any_pct")));
        assertEquals(List.of("test", "ALL", 7, 5, 71.4286, 1, 5, 71.4286,
                4, 2, 1, 25.0, 2, 50.0, 50.0, 100.0), rows.get(4));
        assertEquals(List.of("test", "WITHOUT_IS_OA", 6, 4, 66.6667, 1, 4, 66.6667,
                4, 2, 1, 25.0, 2, 50.0, 50.0, 100.0), rows.get(5));
    }

    @Test public void workbookAndTsvAgreeWithNoSecondAnalysisCall() throws Exception {
        TestCasesRunner runner = new TestCasesRunner("unused");
        runner.TestCases.put("IS_KG", new ArrayList<>(List.of(PAIRED, new TestCase("cenk", "cengi", "IS_KG"))));
        IExternalMorphologicalAnalyzer stub = new IExternalMorphologicalAnalyzer() {
            public void Init() { }
            public String systemName() { return "stub"; }
            public WordAnalyses[] Analyze(List<String> words) {
                assertEquals(List.of("çelengi", "cengi"), words);
                return new WordAnalyses[]{new WordAnalyses("çelengi", new WordParse[]{
                        candidate("çelengi"), candidate("çelenk")}), null};
            }
        };
        Table<String, String, TestCaseResult> table = runner.RunCase("IS_KG", List.of(stub));
        assertTrue(table.get(PAIRED.getCaseName(), "stub").Success);
        Hashtable<String, Table<String, String, TestCaseResult>> tables = new Hashtable<>();
        tables.put("IS_KG", table);
        Path excel = temp.getRoot().toPath().resolve("out.xlsx");
        new TestSuiteReporter(tables).ToExcel(excel.toString(), new String[]{"IS_KG"});
        BenchmarkReport report = new BenchmarkReport();
        for (TestCaseResult result : table.values()) report.add("IS_KG", result.Score);
        Path tsv = temp.getRoot().toPath().resolve("out.tsv");
        report.writeTsv("stub", tsv);
        List<String> lines = Files.readAllLines(tsv);
        try (FileInputStream file = new FileInputStream(excel.toFile()); XSSFWorkbook book = new XSSFWorkbook(file)) {
            assertEquals(1, book.getSheet("Summary").getRow(1).getCell(2).getNumericCellValue(), 0);
            Sheet metrics = book.getSheet("Metrics");
            assertEquals(4, lines.size());
            for (int r = 0; r < lines.size(); r++) {
                String[] values = lines.get(r).split("\t");
                for (int c = 0; c < values.length; c++) {
                    if (r == 0 || c < 2) assertEquals(values[c], metrics.getRow(r).getCell(c).getStringCellValue());
                    else assertEquals(Double.parseDouble(values[c]), metrics.getRow(r).getCell(c).getNumericCellValue(), 0);
                }
            }
        }
    }
}
