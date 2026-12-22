import Tests.BenchmarkReport;
import Tests.BenchmarkScore;
import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Tests.ReviewTables;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Prediction;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.JsonObject;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.ZipFile;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamReader;
import static org.junit.Assert.*;

/** Optional full-size export test. All outputs are synthetic and confined to a temporary directory. */
public class PromptScaleCheck {
    @Rule public TemporaryFolder temp = new TemporaryFolder();

    @Test public void exportAllModelsAndConditionsWithoutInference() throws Exception {
        List<Input> inputs = new LlamaParseOnlyRunner("Resources/Tests/cases3.xlsx").loadInputs();
        Prediction yes = LlamaTurkishWrapper.decode("{\"done\":true,\"response\":\"{\\\"parsed\\\":true,\\\"expression\\\":\\\"ev+NOUN\\\"}\"}");
        Prediction no = LlamaTurkishWrapper.decode("{\"done\":true,\"response\":\"{\\\"parsed\\\":false,\\\"expression\\\":\\\"\\\"}\"}");
        Map<String, BenchmarkReport> reports = new LinkedHashMap<>();
        List<PromptSensitivity.Series> series = new ArrayList<>();
        List<BenchmarkDiagnostics> diagnostics = new ArrayList<>();
        for (String model : MainExcelLlamaParseOnly.MODELS.values()) {
            for (MorphologyPrompt prompt : MorphologyPrompt.values()) {
                JsonObject meta = new JsonObject();
                meta.addProperty("digest", "synthetic-" + model);
                PromptSensitivity.Series run = new PromptSensitivity.Series(model, prompt, meta);
                BenchmarkReport report = new BenchmarkReport();
                BenchmarkDiagnostics audit = new BenchmarkDiagnostics(model + "/" + prompt);
                for (Input input : inputs) {
                    boolean proper = input.CategoryID.equals("IS_OA");
                    Prediction p = (prompt == MorphologyPrompt.ONE_A ? !proper :
                            prompt == MorphologyPrompt.ONE_B || prompt == MorphologyPrompt.ZERO && proper) ? yes : no;
                    Wrappers.WordAnalyses analysis = p.asAnalysis(input.token);
                    BenchmarkScore score = BenchmarkScore.evaluate(input, analysis);
                    audit.add(input, analysis, score, p);
                    run.add(input, p, score);
                    report.add(input.CategoryID, score);
                }
                series.add(run);
                diagnostics.add(audit);
                reports.put(model + "/" + prompt, report);
            }
        }
        ReviewTables tables = new ReviewTables(reports);
        BenchmarkDiagnostics.tables(tables, diagnostics);
        PromptSensitivity.addTables(tables, series);
        Path out = temp.newFolder().toPath();
        tables.export(out);
        try (Stream<String> rows = Files.lines(out.resolve("casediagnostics.tsv"))) {
            assertEquals(1 + 21 * 28900, rows.count());
        }
        try (Stream<String> rows = Files.lines(out.resolve("promptcases.tsv"))) {
            assertEquals(1 + 3 * 28900, rows.count());
        }
        assertEquals(1 + 3 * 2 * 16 * 6, Files.readAllLines(out.resolve("sensitivity.tsv")).size());
        assertEquals(1 + 3 * 15 * 16 * 6, Files.readAllLines(out.resolve("pairedchanges.tsv")).size());
        assertTrue(Files.readAllLines(out.resolve("promptmacro.tsv")).contains(
                "llama3.1:8b\tONE\tALL\tCOVERAGE\t14\t7.1429\t92.8571\t100.0\t0.0\t64.2857\t"
                        + "45.5503\t0.0\t100.0\t100.0"));
        try (ZipFile excel = new ZipFile(out.resolve("tables.xlsx").toFile())) {
            assertNotNull(excel.getEntry("xl/workbook.xml"));
            // Read the streamed case sheet without loading four million cells into an XSSFWorkbook.
            long sheetCount = excel.stream().filter(e -> e.getName().matches("xl/worksheets/sheet[0-9]+.xml")).count();
            String sheet = "xl/worksheets/sheet" + sheetCount + ".xml";
            assertNotNull(excel.getEntry(sheet));
            try (java.io.InputStream xml = excel.getInputStream(excel.getEntry(sheet))) {
                XMLStreamReader reader = XMLInputFactory.newFactory().createXMLStreamReader(xml);
                int rows = 0;
                while (reader.hasNext()) {
                    if (reader.next() == XMLStreamConstants.START_ELEMENT && reader.getLocalName().equals("row")) rows++;
                }
                reader.close();
                assertEquals(86701, rows);
            }
        }
    }
}
