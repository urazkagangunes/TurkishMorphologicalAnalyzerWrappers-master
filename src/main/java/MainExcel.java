import MorphologicalAnalysis.FsmMorphologicalAnalyzer;
import Tests.TestCaseResult;
import Tests.TestCasesRunner;
import Tests.TestSuiteReporter;
import Wrappers.Dilbaz.DilbazWrapper;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.ITU.ITUWebWrapper;
import com.google.common.collect.Table;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

public class MainExcel {

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--legacy-excel")) {
            legacyExcel();
        } else {
            MainExcelLlamaParseOnly.main(args);
        }
    }

    private static void legacyExcel() throws IOException, InterruptedException {
        //Analyzers
        List<IExternalMorphologicalAnalyzer> analyzers = new ArrayList<>();
        IExternalMorphologicalAnalyzer dilbaz = new DilbazWrapper(new FsmMorphologicalAnalyzer(10000000));
        analyzers.add(dilbaz);
        analyzers.add(new LlamaTurkishWrapper("llama3.1:8b"));
        //analyzers.add(new ZemberekWrapper());
        //analyzers.add(new ITUWebWrapper(2000)); //2000: Büyük 2 attr iptal edildiğinde 1-2 saat içinde itü başarıyla çalıştı.
        //analyzers.add((new TRMorphWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\TRmorph","WinLauncher.bat")));
        //analyzers.add(new SakOfflineWrapper("Resources\\Sak\\Cases1-parsed.txt"));      //TODO:case3 offline - case'ler çok fazla değişmedi.
        //analyzers.add(new GoogleAnalyzerWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\GoogleAnalyzer", "GoogleLauncher.bat"));//Yaklaşık 30 dakika kadar sürüyor
        //analyzers.add(new Wrappers.MorTur.MorTurWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\MorTur", "MorTurLauncher.bat"));



        //TestCases
        TestCasesRunner runner = new TestCasesRunner("Resources\\Tests\\cases3.xlsx");
        Table<String,String, TestCaseResult> table1 = runner.RunCase("IS_OA",analyzers);        //TODO: Bir kerede hepsini run et.      /büyük.
        Table<String,String, TestCaseResult> table2 = runner.RunCase("IS_UU",analyzers);
        Table<String,String, TestCaseResult> table3 = runner.RunCase("IS_UUU",analyzers);
        Table<String,String, TestCaseResult> table4 = runner.RunCase("IS_BILES",analyzers);
        Table<String,String, TestCaseResult> table5 = runner.RunCase("IS_BI_SI",analyzers);
        Table<String,String, TestCaseResult> table6 = runner.RunCase("IS_CA",analyzers);
        Table<String,String, TestCaseResult> table7 = runner.RunCase("IS_ST",analyzers);
        Table<String,String, TestCaseResult> table8 = runner.RunCase("IS_SD",analyzers);        //büyük
        Table<String,String, TestCaseResult> table9 = runner.RunCase("F_SD",analyzers);
        Table<String,String, TestCaseResult> table10 = runner.RunCase("F_GUD",analyzers);
        Table<String,String, TestCaseResult> table11 = runner.RunCase("F_GUDO",analyzers);
        Table<String,String, TestCaseResult> table12 = runner.RunCase("IS_UD",analyzers);
        Table<String,String, TestCaseResult> table13 = runner.RunCase("F_UD",analyzers);
        Table<String,String, TestCaseResult> table14 = runner.RunCase("IS_KG",analyzers);

        Hashtable<String,Table<String,String,TestCaseResult>> tables = new Hashtable<>();
        tables.put("IS_OA",table1);     //Bu zorunlu şimdilik. Excel şemasını buradan okuyoruz.
        tables.put("IS_UU",table2);
        tables.put("IS_UUU",table3);
        tables.put("IS_BILES",table4);
        tables.put("IS_BI_SI",table5);
        tables.put("IS_CA",table6);
        tables.put("IS_ST",table7);
        tables.put("IS_SD",table8);
        tables.put("F_SD",table9);
        tables.put("F_GUD",table10);
        tables.put("F_GUDO",table11);
        tables.put("IS_UD",table12);
        tables.put("F_UD",table13);
        tables.put("IS_KG",table14);

        //Reports
        TestSuiteReporter reporter = new TestSuiteReporter(tables);
        reporter.ToExcel("Resources\\Tests\\zllama-dilbaz.xlsx",new String[]{"IS_OA","IS_UU","IS_UUU","IS_BILES","IS_BI_SI","IS_CA","IS_ST","IS_SD","F_SD","F_GUD","F_GUDO","IS_UD","F_UD","IS_KG"});
        //
    }

    public static void log(String msg){
        System.out.println(msg);
    }

}
