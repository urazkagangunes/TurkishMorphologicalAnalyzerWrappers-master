package Tests;

import com.google.common.collect.Table;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.*;
import java.util.Hashtable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import Wrappers.WordParse;

public class TestSuiteReporter {

    private Hashtable<String,Table<String,String,TestCaseResult>> Tables;
    public TestSuiteReporter(Hashtable<String,Table<String,String,TestCaseResult>> tables) {
        Tables = tables;
    }

    public void ToConsole(Table<String,String,TestCaseResult> table){       //TODO:
        for (String row : table.rowKeySet()) {
            TestCaseResult result = table.get(row,"DilbazWrapper");
            log(row + ": " + result.Success);
        }
    }
    private static void log(String msg){
        System.out.println(msg);
    }

    public void ToExcel(String outFilePath, String[] categoriesOrder) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            buildWorkbook(workbook, categoriesOrder);
            try (FileOutputStream out = new FileOutputStream(outFilePath)) {
                workbook.write(out);
            }
        }
    }

    private void buildWorkbook(Workbook workbook, String[] categoriesOrder) {
        Map<String, BenchmarkReport> reports = new LinkedHashMap<>();

        //style
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        CellStyle headerCellStyle = workbook.createCellStyle();
        headerCellStyle.setFont(headerFont);

        //loop
        int sheetIndex = 0;
        for (String category : categoriesOrder) {
            Table<String,String,TestCaseResult> table = Tables.get(category);
            if (table == null) continue;
            log("Building sheet for category " + category + " ....");
            Sheet exSheet = workbook.createSheet(category);
            workbook.setSheetOrder(category,sheetIndex);

            //header columns
            Row exHeaderRow = exSheet.createRow(0);
            Cell cell = exHeaderRow.createCell(0);
            cell.setCellValue("Case") ;
            cell.setCellStyle(headerCellStyle);
            int headerColIndex = 1;
            for (String column : table.columnKeySet()) {
                //true col
                Cell c1 = exHeaderRow.createCell(headerColIndex);
                String maShortName = column.replace("Wrapper","");
                c1.setCellValue(maShortName);
                c1.setCellStyle(headerCellStyle);
                Cell c2 = exHeaderRow.createCell(headerColIndex+1);
                c2.setCellValue(maShortName + " Expr");
                c2.setCellStyle(headerCellStyle);
                headerColIndex+=2;
            }

            //rows
            int rowIndex = 1;
            for (String row : table.rowKeySet()) {
                //1st column: word
                Row exRow = exSheet.createRow(rowIndex);
                Cell exCell1 = exRow.createCell(0);
                exCell1.setCellValue(row);

                //other a columns
                int colIndex = 1;
                for (String column : table.columnKeySet()) {
                    TestCaseResult result = table.get(row,column);
                    //bool col
                    exRow.createCell(colIndex).setCellValue(result.Success);
                    BenchmarkScore score = result.Score == null
                            ? BenchmarkScore.evaluate(result.Case, result.Analysis) : result.Score;
                    reports.computeIfAbsent(column, k -> new BenchmarkReport()).add(category, score);
                    WordParse[] parses = result.Analysis == null ? null : result.Analysis.Parses;
                    if (parses != null && parses.length > 0 && parses[0] != null && parses[0].Expression != null) {
                        exRow.createCell(colIndex+1).setCellValue(parses[0].Expression + " (" + parses.length + " parses)");
                    }
                    colIndex += 2;
                }
                if(rowIndex % 1000 == 0) log(rowIndex + " written already...");
                rowIndex++;
            }

            //style
            int totalColumns = (table.columnKeySet().size() * 2) + 1;
            for(int i = 0; i < totalColumns; i++) {
                exSheet.autoSizeColumn(i);
            }
            sheetIndex++;
        }

        //Summary
        log("Building Summary sheet...");
        BuildSummarySheet(workbook,headerCellStyle);

        Sheet metrics = workbook.createSheet("Metrics");
        Row header = metrics.createRow(0);
        for (int i = 0; i < BenchmarkReport.HEADER.size(); i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(BenchmarkReport.HEADER.get(i));
            cell.setCellStyle(headerCellStyle);
        }
        int index = 1;
        for (Map.Entry<String, BenchmarkReport> entry : reports.entrySet()) {
            for (List<Object> values : entry.getValue().rows(entry.getKey())) {
                Row row = metrics.createRow(index++);
                for (int i = 0; i < values.size(); i++) {
                    Cell cell = row.createCell(i);
                    Object value = values.get(i);
                    if (value instanceof Number) cell.setCellValue(((Number) value).doubleValue());
                    else cell.setCellValue(value.toString());
                }
            }
        }
        metrics.createFreezePane(2, 1);
        for (int i = 0; i < BenchmarkReport.HEADER.size(); i++) metrics.autoSizeColumn(i);
    }

    protected void BuildSummarySheet(Workbook workbook, CellStyle headerStyle){
        Sheet exSheet = workbook.createSheet("Summary");        //TODO: order.

        //headers
        Row exHeaderRow = exSheet.createRow(0);
        int maIndex = 2;        //en sol üst row bış.
        java.util.Set<String> systems = Tables.elements().nextElement().columnKeySet();
        int maSize = systems.size();
        for (String ma : systems) {
            String maShort = ma.replace("Wrapper","");
            Cell cellTotal = exHeaderRow.createCell(1);
            cellTotal.setCellValue("Total");
            cellTotal.setCellStyle(headerStyle);
            Cell cell = exHeaderRow.createCell(maIndex);
            cell.setCellValue(maShort);
            cell.setCellStyle(headerStyle);
            maIndex++;
        }

        int rowIndex=1;
        for (String catName : Tables.keySet()) {
            Table<String,String,TestCaseResult> table = Tables.get(catName);

            //left cate names.
            Row exRow = exSheet.createRow(rowIndex);
            Cell cellLeftCat = exRow.createCell(0);
            cellLeftCat.setCellValue(catName);
            cellLeftCat.setCellStyle(headerStyle);

            //total count
            exRow.createCell(1).setCellValue(CountTotalCases(catName));

            //values
            maIndex=2;
            for (String ma : systems) {
                int value = CountScore(catName,ma,true);
                exRow.createCell(maIndex).setCellValue(value);
                maIndex++;
            }
            rowIndex++;
        }

        //style
        int totalColumns = (maSize) +2;
        for(int i = 0; i < totalColumns; i++) {
            exSheet.autoSizeColumn(i);
        }

    }

    public int CountScore(String categoryName, String ma, Boolean success){
        Table<String,String,TestCaseResult> table = Tables.get(categoryName);
        int count = 0;
        for (String word : table.rowKeySet()) {
            TestCaseResult result = table.get(word,ma);
            if(result.Success == success) count++;
        }
        return count;
    }
    public int CountTotalCases(String categoryName){
        Table<String,String,TestCaseResult> table = Tables.get(categoryName);
        return table.rowKeySet().size();
    }
}
