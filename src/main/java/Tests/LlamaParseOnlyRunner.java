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

    public static final List<String> CATEGORIES = List.of("IS_OA", "IS_UU", "IS_UUU", "IS_BILES",
            "IS_BI_SI", "IS_CA", "IS_ST", "IS_SD", "F_SD", "F_GUD", "F_GUDO", "IS_UD", "F_UD", "IS_KG");

    public static final class Input extends TestCase {
        public final String id;
        public final String token;

        private Input(String sheet, int row, String first, String second, Function<TestCase, String> selector) {
            super(first, second, sheet);
            id = sheet + ":" + row;
            token = selector.apply(this);
            if (token.isEmpty()) throw new IllegalArgumentException("Missing token at " + id);
        }
    }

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
        try (FileInputStream fis = new FileInputStream(ExcelPath);
             Workbook workbook = new XSSFWorkbook(fis)) {
            return new ArrayList<>(readSheet(workbook, sheetName));
        }
    }

    public List<Input> loadInputs() throws IOException {
        List<Input> cases = new ArrayList<>();
        try (FileInputStream fis = new FileInputStream(ExcelPath);
             Workbook workbook = new XSSFWorkbook(fis)) {
            for (String category : CATEGORIES) cases.addAll(readSheet(workbook, category));
        }
        return cases;
    }

    private List<Input> readSheet(Workbook workbook, String name) throws IOException {
        Sheet sheet = workbook.getSheet(name);
        if (sheet == null) throw new IOException("Missing sheet: " + name);
        List<Input> cases = new ArrayList<>();
        Function<TestCase, String> selector = SelectAnalysisField(name);
        DataFormatter formatter = new DataFormatter(Locale.ROOT);
        // cases3.xlsx has no headers. Keep physical row numbers even across blank lines.
        for (Row row : sheet) {
            String first = formatter.formatCellValue(row.getCell(0)).trim();
            String second = formatter.formatCellValue(row.getCell(1)).trim();
            if (first.isEmpty() && second.isEmpty()) continue;
            cases.add(new Input(name, row.getRowNum() + 1, first, second, selector));
        }
        return cases;
    }
}
