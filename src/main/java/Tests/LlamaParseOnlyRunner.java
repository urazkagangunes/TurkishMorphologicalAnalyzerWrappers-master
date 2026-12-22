package Tests;

import Wrappers.IExternalMorphologicalAnalyzer;
import com.google.common.collect.Table;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.*;

/** Shared workbook reader. The original class name is retained for existing callers. */
public class LlamaParseOnlyRunner {
    public static final List<String> CATEGORIES = BenchmarkScore.CATEGORIES;

    public static final class Input extends TestCase {
        public final String id;
        public final String token;

        private Input(String sheet, int row, String first, String second) {
            super(first, second, sheet);
            id = sheet + ":" + row;
            token = BenchmarkScore.token(this);
            if (token.isEmpty()) throw new IllegalArgumentException("Missing token at " + id);
            if (BenchmarkScore.hasReference(sheet) && first.isEmpty()) {
                throw new IllegalArgumentException("Missing reference at " + id);
            }
        }
    }

    private final String excelPath;

    public LlamaParseOnlyRunner(String excelPath) {
        this.excelPath = excelPath;
    }

    public Table<String, String, TestCaseResult> RunCaseParseOnly(String categoryName,
            List<IExternalMorphologicalAnalyzer> analyzers) throws IOException {
        return new TestCasesRunner(excelPath).RunCase(categoryName, analyzers);
    }

    public List<Input> loadInputs() throws IOException {
        List<Input> cases = new ArrayList<>();
        try (FileInputStream fis = new FileInputStream(excelPath);
             Workbook workbook = new XSSFWorkbook(fis)) {
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            for (String name : CATEGORIES) {
                Sheet sheet = workbook.getSheet(name);
                if (sheet == null) throw new IOException("Missing sheet: " + name);
                // The workbook is headerless. Preserve physical row numbers across blank lines.
                for (Row row : sheet) {
                    String first = formatter.formatCellValue(row.getCell(0)).trim();
                    String second = formatter.formatCellValue(row.getCell(1)).trim();
                    if (first.isEmpty() && second.isEmpty()) continue;
                    cases.add(new Input(name, row.getRowNum() + 1, first, second));
                }
            }
        }
        return cases;
    }
}
