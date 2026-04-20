package Tests;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import com.google.common.collect.HashBasedTable;
import com.google.common.collect.Table;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class LlamaParseOnlyRunner {

    protected String ExcelPath;

    public LlamaParseOnlyRunner(String excelPath) {
        ExcelPath = excelPath;
    }

    public Table<String, String, TestCaseResult> RunCaseParseOnly(String categoryName,
                                                                  List<IExternalMorphologicalAnalyzer> analyzers) throws IOException {
        ArrayList<TestCase> cases = LoadCases(categoryName);

        Table<String, String, TestCaseResult> table = HashBasedTable.create();

        for (IExternalMorphologicalAnalyzer analyzer : analyzers) {
            TestCaseResult[] results = RunParseOnly(analyzer, cases, SelectAnalysisField(categoryName));

            for (TestCaseResult result : results) {
                table.put(result.Case.getCaseName(), analyzer.getClass().getSimpleName(), result);
            }
        }

        return table;
    }

    protected TestCaseResult[] RunParseOnly(IExternalMorphologicalAnalyzer analyzer,
                                            ArrayList<TestCase> cases,
                                            Function<TestCase, String> analysisFieldSelector) {

        List<String> words = cases.stream()
                .map(analysisFieldSelector)
                .collect(Collectors.toList());

        WordAnalyses[] analyses = analyzer.Analyze(words);

        TestCaseResult[] results = new TestCaseResult[cases.size()];

        for (int i = 0; i < cases.size(); i++) {
            TestCaseResult result = new TestCaseResult();
            result.Case = cases.get(i);
            result.Analysis = analyses[i];
            result.Success = analyses[i] != null
                    && analyses[i].Parses != null
                    && analyses[i].Parses.length > 0;

            results[i] = result;
        }

        return results;
    }

    protected Function<TestCase, String> SelectAnalysisField(String categoryName) {
        switch (categoryName) {
            case "IS_OA":
            case "IS_BILES":
            case "IS_CA":
                return tc -> tc.Column1;

            case "IS_UU":
            case "IS_UUU":
            case "IS_BI_SI":
            case "IS_ST":
            case "IS_SD":
            case "F_SD":
            case "F_GUD":
            case "F_GUDO":
            case "IS_UD":
            case "F_UD":
            case "IS_KG":
                return tc -> tc.Column2;

            default:
                return tc -> tc.Column1;
        }
    }

    protected ArrayList<TestCase> LoadCases(String sheetName) throws IOException {
        ArrayList<TestCase> cases = new ArrayList<>();

        try (FileInputStream fis = new FileInputStream(ExcelPath);
             Workbook workbook = new XSSFWorkbook(fis)) {

            Sheet sheet = workbook.getSheet(sheetName);
            if (sheet == null) {
                throw new RuntimeException("Sheet bulunamadı: " + sheetName);
            }

            boolean firstRow = true;
            for (Row row : sheet) {
                if (firstRow) {
                    firstRow = false;
                    continue;
                }

                String c1 = GetCellString(row.getCell(0));
                String c2 = GetCellString(row.getCell(1));

                if ((c1 == null || c1.trim().isEmpty()) &&
                        (c2 == null || c2.trim().isEmpty())) {
                    continue;
                }

                TestCase tc = new TestCase(c1, c2, sheetName);
                cases.add(tc);
            }
        }

        return cases;
    }

    protected String GetCellString(Cell cell) {
        if (cell == null) return "";
        cell.setCellType(CellType.STRING);
        return cell.getStringCellValue() == null ? "" : cell.getStringCellValue().trim();
    }
}
