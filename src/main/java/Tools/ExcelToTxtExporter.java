package Tools;

import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.eventusermodel.XSSFSheetXMLHandler;
import org.apache.poi.xssf.eventusermodel.ReadOnlySharedStringsTable;
import org.apache.poi.xssf.model.StylesTable;
import org.apache.poi.xssf.usermodel.XSSFComment;
import org.xml.sax.InputSource;
import org.xml.sax.XMLReader;

import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Objects;

public class ExcelToTxtExporter {

    public static void main(String[] args) throws Exception {
        String xlsxPath = "C:\\Users\\ASUS\\Desktop\\Tübitak\\Morpholacigal Analyzer\\MorfolojikAnaliz.xlsx";

        exportFirstColumnToTxt(xlsxPath, "Fiil", Paths.get("Datas", "F_VERB"), true);
        exportFirstColumnToTxt(xlsxPath, "İsim-Sıfat", Paths.get("Datas", "IS_NOUN_ADJ"), true);

        System.out.println("Bitti. Datas/ altına yazıldı.");
    }

    public static void exportFirstColumnToTxt(String xlsxPath,
                                              String sheetName,
                                              Path outTxtPath,
                                              boolean skipHeader) throws Exception {

        Objects.requireNonNull(xlsxPath, "xlsxPath");
        Objects.requireNonNull(sheetName, "sheetName");
        Objects.requireNonNull(outTxtPath, "outTxtPath");

        Path parent = outTxtPath.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);

        try (OPCPackage pkg = OPCPackage.open(new File(xlsxPath));
             BufferedWriter out = Files.newBufferedWriter(outTxtPath, StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {

            XSSFReader reader = new XSSFReader(pkg);
            StylesTable styles = reader.getStylesTable();
            ReadOnlySharedStringsTable sst = new ReadOnlySharedStringsTable(pkg);
            DataFormatter formatter = new DataFormatter();

            // Sheet'i isme göre bul
            XSSFReader.SheetIterator it = (XSSFReader.SheetIterator) reader.getSheetsData();
            InputStream sheetStream = null;
            String foundName = null;

            while (it.hasNext()) {
                InputStream is = it.next();
                String name = it.getSheetName();
                if (sheetName.equals(name)) {
                    sheetStream = is;
                    foundName = name;
                    break;
                } else {
                    is.close();
                }
            }

            if (sheetStream == null) {
                throw new IllegalArgumentException("Sheet bulunamadı: '" + sheetName + "'. Excel içindeki sheet adını birebir kontrol et.");
            }

            // SAX handler: sadece A kolonu yaz
            XSSFSheetXMLHandler.SheetContentsHandler handler = new XSSFSheetXMLHandler.SheetContentsHandler() {
                private String colAValue = null;

                @Override
                public void startRow(int rowNum) {
                    colAValue = null;
                }

                @Override
                public void endRow(int rowNum) {
                    try {
                        if (skipHeader && rowNum == 0) return;
                        if (colAValue == null) return;

                        String v = colAValue.trim();
                        if (!v.isEmpty()) {
                            out.write(v);
                            out.newLine();
                        }
                    } catch (IOException e) {
                        throw new RuntimeException(e);
                    }
                }

                @Override
                public void cell(String cellReference, String formattedValue, XSSFComment comment) {
                    if (cellReference != null && cellReference.startsWith("A")) {
                        colAValue = formattedValue;
                    }
                }

                @Override
                public void headerFooter(String text, boolean isHeader, String tagName) {
                    // ignore
                }
            };

            // POI 3.15 uyumlu XMLReader üret
            XMLReader xmlReader = createXmlReader();
            xmlReader.setContentHandler(new XSSFSheetXMLHandler(styles, sst, handler, formatter, false));

            try (InputStream is = sheetStream) {
                xmlReader.parse(new InputSource(is));
            }

            System.out.println("OK -> Sheet: " + foundName + " | Out: " + outTxtPath.toAbsolutePath());
        }
    }

    private static XMLReader createXmlReader() throws Exception {
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        SAXParser saxParser = factory.newSAXParser();
        return saxParser.getXMLReader();
    }
}
