package Tests;

import Tools.StringHelper;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.common.collect.ArrayTable;
import com.google.common.collect.Lists;
import com.google.common.collect.Table;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.xssf.usermodel.XSSFCell;
import org.apache.poi.xssf.usermodel.XSSFRow;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

public class TestCasesRunner {

    public Hashtable<String,ArrayList<TestCase>> TestCases = new Hashtable<>();
    public String FilePath;
    public TestCasesRunner(String filePath) {
        FilePath = filePath;
    }

    public void RunCases() throws IOException {
        LoadCases();
    }
    public Table RunCase(String categoryName, List<IExternalMorphologicalAnalyzer> mas) throws IOException {
        //load cases
        XSSFWorkbook wb = LoadWorkbook();
        ArrayList<TestCase> cases = ReadCases(wb,categoryName);

        //create table.
        ArrayList<String> words = Lists.newArrayList();
        for (TestCase aCase : cases) {
            words.add(aCase.getCaseName());
        }
        ArrayList<String> columns = Lists.newArrayList();
        for (IExternalMorphologicalAnalyzer ma : mas) {
            columns.add(ma.getClass().getSimpleName());
        }
        Table<String, String, TestCaseResult> table = ArrayTable.create(words,columns);

        //run
        for (IExternalMorphologicalAnalyzer ma : mas) {
            String maName = ma.getClass().getSimpleName();
            TestCaseResult[] testCaseResults = RunOracles(ma,cases,categoryName);
            for (TestCaseResult result : testCaseResults) {
                table.put(result.Case.getCaseName(),maName,result);
            }
        }
        return table;
    }

    protected TestCaseResult[] RunOracles(IExternalMorphologicalAnalyzer ma, ArrayList<TestCase> cases, String categoryName){
        TestCaseResult[] results = null;
        switch (categoryName){
            case "IS_OA":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column1,null,0);
                break;
            case "IS_UU":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
            case "IS_UUU":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1, 0);
                break;
            case "IS_BILES":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column1,null,0);
                break;
            case "IS_BI_SI":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,2);
                break;
            case "IS_CA":
                results = RunOracleForCategory(ma,cases, testCase -> testCase.Column1,null,0);
                break;
            case "IS_ST":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
            case "IS_SD":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
            case "F_SD":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
            case "F_GUD":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
            case "F_GUDO":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
            case "IS_UD":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
            case "F_UD":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
            case "IS_KG":
                results = RunOracleForCategory(ma,cases,testCase -> testCase.Column2, testCase -> testCase.Column1,0);
                break;
        }
        if(results == null) throw new RuntimeException("Category " + categoryName + " is not supported!");
        return results;
    }

    public TestCaseResult[] RunOracleForCategory(IExternalMorphologicalAnalyzer ma, ArrayList<TestCase> cases, Function<TestCase,String> analysisFieldSelector, Function<TestCase,String> rootFormSelector, int rootLastWordTolerance){
        WordAnalyses[] wordAnalyses = ma.Analyze(cases.stream().map(analysisFieldSelector).collect(Collectors.toList()));
        TestCaseResult[] results = new TestCaseResult[cases.size()];
        int caseID = 0;
        for (WordAnalyses analyze : wordAnalyses) {
            TestCaseResult result = new TestCaseResult();
            result.Analysis = analyze;
            TestCase testCase = cases.get(caseID);
            result.Case = testCase;

            //Oracle
            if (rootFormSelector == null){      //test parsing only.
                result.Success = analyze.Parses.length > 0;
            }
            else{   //test found root(s) on rootForm column
                if (analyze.Parses.length == 0)
                    result.Success = false;
                else {
                    String rootToMatch = rootFormSelector.apply(testCase);       //TODO: Casing ??? OzelIsımlerde?
                    for (WordParse parse : analyze.Parses) {
                        if(parse == null) continue;//!
                        if(StringUtils.isEmpty(parse.Root)) continue;
                        if(rootLastWordTolerance <= 0){
                            if(rootToMatch.equals(parse.Root)) result.Success = true;       //no tolerance. expecting exact match.
                        }
                        else{
                            if(rootToMatch.equals(parse.Root) || StringHelper.RemoveLastChars(rootToMatch,rootLastWordTolerance).equals(parse.Root)) result.Success = true;      //checking a match with a tolerance.
                        }

                    }
                }
            }

            results[caseID] = result;
            caseID++;
        }
        return results;
    }

    protected XSSFWorkbook LoadWorkbook() throws IOException {
        InputStream ExcelFileToRead = new FileInputStream(FilePath);
        XSSFWorkbook wb = new XSSFWorkbook(ExcelFileToRead);
        return wb;
    }
    public void LoadCases() throws IOException {
        XSSFWorkbook wb = LoadWorkbook();
        Hashtable<String,ArrayList<TestCase>> testCases = new Hashtable<>();
        String[] categories = new String[]{"IS_OA","IS_UU","IS_UUU","IS_BILES","IS_BI_SI","IS_CA","IS_ST","IS_SD","F_SD","F_GUDO","IS_UD","F_UD","IS_KG"};
        for (String category : categories) {
            ArrayList<TestCase> cases = ReadCases(wb,category);
            testCases.put(category,cases);
        }
    }
    protected ArrayList<TestCase> ReadCases(XSSFWorkbook workbook, String categorySheetName){
        XSSFSheet sheet = workbook.getSheet(categorySheetName);
        ArrayList<TestCase> cases = new ArrayList<>();

        //rows
        Iterator rows = sheet.rowIterator();
        XSSFRow row;

        //columns
        while (rows.hasNext()) {
            row=(XSSFRow) rows.next();
            TestCase testCase = new TestCase();
            XSSFCell c0 = row.getCell(0);
            XSSFCell c1 = row.getCell(1);
            XSSFCell c2 = row.getCell(2);
            if(c0 != null) testCase.Column1 = c0.getStringCellValue();
            if(c1 != null) testCase.Column2 = c1.getStringCellValue();
            //if(c2 != null) testCase.Column3 = c2.getStringCellValue();

            cases.add(testCase);
        }
        return cases;
    }

    public void log(String msg){
        System.out.println(msg);
    }

}
