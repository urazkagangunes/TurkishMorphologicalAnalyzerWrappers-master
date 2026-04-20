import MorphologicalAnalysis.FsmMorphologicalAnalyzer;
import Tests.LlamaParseOnlyRunner;
import Tests.TestCaseResult;
import Tests.TestSuiteReporter;
import Wrappers.Dilbaz.DilbazWrapper;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import com.google.common.collect.Table;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

public class MainExcelLlamaParseOnly {

    public static void main(String[] args) throws IOException {
        List<IExternalMorphologicalAnalyzer> analyzers = new ArrayList<>();

        // Daha hızlı test için burada hafif bir model kullanman daha mantıklı.
        // Elinde ne kuruluysa onu yaz:
        // "llama3.1:8b"
        // "llama3.2:1b"
        // "qwen2.5:1.5b"
        LlamaTurkishWrapper llama = new LlamaTurkishWrapper("llama3.1:8b");
        llama.Debug = true;
        llama.MaxRetries = 2;
        analyzers.add(llama);

        analyzers.add(new DilbazWrapper(new FsmMorphologicalAnalyzer(10000000)));

        LlamaParseOnlyRunner runner = new LlamaParseOnlyRunner("Resources\\Tests\\cases3.xlsx");

        Table<String,String, TestCaseResult> table1 = runner.RunCaseParseOnly("IS_OA", analyzers);
        Table<String,String, TestCaseResult> table2 = runner.RunCaseParseOnly("IS_UU", analyzers);
        Table<String,String, TestCaseResult> table3 = runner.RunCaseParseOnly("IS_UUU", analyzers);
        Table<String,String, TestCaseResult> table4 = runner.RunCaseParseOnly("IS_BILES", analyzers);
        Table<String,String, TestCaseResult> table5 = runner.RunCaseParseOnly("IS_BI_SI", analyzers);
        Table<String,String, TestCaseResult> table6 = runner.RunCaseParseOnly("IS_CA", analyzers);
        Table<String,String, TestCaseResult> table7 = runner.RunCaseParseOnly("IS_ST", analyzers);
        Table<String,String, TestCaseResult> table8 = runner.RunCaseParseOnly("IS_SD", analyzers);
        Table<String,String, TestCaseResult> table9 = runner.RunCaseParseOnly("F_SD", analyzers);
        Table<String,String, TestCaseResult> table10 = runner.RunCaseParseOnly("F_GUD", analyzers);
        Table<String,String, TestCaseResult> table11 = runner.RunCaseParseOnly("F_GUDO", analyzers);
        Table<String,String, TestCaseResult> table12 = runner.RunCaseParseOnly("IS_UD", analyzers);
        Table<String,String, TestCaseResult> table13 = runner.RunCaseParseOnly("F_UD", analyzers);
        Table<String,String, TestCaseResult> table14 = runner.RunCaseParseOnly("IS_KG", analyzers);

        Hashtable<String, Table<String,String,TestCaseResult>> tables = new Hashtable<>();
        tables.put("IS_OA", table1);
        tables.put("IS_UU", table2);
        tables.put("IS_UUU", table3);
        tables.put("IS_BILES", table4);
        tables.put("IS_BI_SI", table5);
        tables.put("IS_CA", table6);
        tables.put("IS_ST", table7);
        tables.put("IS_SD", table8);
        tables.put("F_SD", table9);
        tables.put("F_GUD", table10);
        tables.put("F_GUDO", table11);
        tables.put("IS_UD", table12);
        tables.put("F_UD", table13);
        tables.put("IS_KG", table14);

        TestSuiteReporter reporter = new TestSuiteReporter(tables);
        reporter.ToExcel(
                "Resources\\Tests\\llama-parse-few-shot-2026-1.xlsx",
                new String[]{"IS_OA","IS_UU","IS_UUU","IS_BILES","IS_BI_SI","IS_CA","IS_ST","IS_SD","F_SD","F_GUD","F_GUDO","IS_UD","F_UD","IS_KG"}
        );
    }
}