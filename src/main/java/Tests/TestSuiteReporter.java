package Tests;

import com.google.common.collect.Table;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.io.*;
import java.util.Hashtable;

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
        Workbook workbook = new XSSFWorkbook();

        //style
        Font headerFont = workbook.createFont();
        headerFont.setBold(true);
        CellStyle headerCellStyle = workbook.createCellStyle();
        headerCellStyle.setFont(headerFont);

        //loop
        int sheetIndex = 0;
        for (String category : categoriesOrder) {
            Table<String,String,TestCaseResult> table = Tables.get(category);
            if(table == null) continue;;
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
                    String firstExpr = null;
                    if(result.Success)
                        firstExpr = result.Analysis.Parses[0].Expression + " (" + result.Analysis.Parses.length + " parses)";
                    else{
                        if(result.Analysis.Parses != null){
                            if (result.Analysis.Parses.length >= 1) firstExpr = result.Analysis.Parses[0].Expression +" (" + result.Analysis.Parses.length + " parses)";   //yanlışsa da kaydet.
                        }
                    }
                    exRow.createCell(colIndex+1).setCellValue(firstExpr);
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

        // Write the output to a file   //TODO: add finally.
        log("Writing to excel file...");
        FileOutputStream fileOut = new FileOutputStream(outFilePath);
        workbook.write(fileOut);
        fileOut.close();
        workbook.close();
    }

    protected void BuildSummarySheet(Workbook workbook, CellStyle headerStyle){
        Sheet exSheet = workbook.createSheet("Summary");        //TODO: order.

        //headers
        Row exHeaderRow = exSheet.createRow(0);
        int maIndex = 2;        //en sol üst row bış.
        int maSize = Tables.get("IS_UU").columnKeySet().size();     //TODO: Fİnd the first enabled column.
        for (String ma : Tables.get("IS_UU").columnKeySet()) {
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
            for (String ma : table.columnKeySet()) {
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
