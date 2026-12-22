package Tests;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/** Pass only systems evaluated on the same physical case IDs. */
public final class ReviewTables {
    private final Map<String, List<String>> headers = new LinkedHashMap<>();
    private final Map<String, Iterable<List<Object>>> data = new LinkedHashMap<>();
    private boolean streamWorkbook;
    private final Set<String> tsvOnly = new HashSet<>();

    public ReviewTables() { }

    public ReviewTables(Map<String, BenchmarkReport> systems) {
        List<List<Object>> metrics = new ArrayList<>(), means = new ArrayList<>(), counts = new ArrayList<>();
        systems.forEach((system, report) -> {
            metrics.addAll(report.rows(system));
            means.addAll(report.averages(system));
            counts.addAll(report.candidates(system));
        });
        add("Metrics", BenchmarkReport.HEADER, metrics);
        add("Averages", BenchmarkReport.AVERAGES, means);
        add("Candidates", BenchmarkReport.CANDIDATES, counts);
        List<List<Object>> comparison = new ArrayList<>();
        for (String system : systems.keySet()) {
            for (String measure : List.of("COVERAGE", "BENCHMARK")) {
                Map<String, List<Object>> scopes = new HashMap<>();
                for (List<Object> row : means) {
                    if (row.get(0).equals(system) && row.get(2).equals(measure)) scopes.put((String) row.get(1), row);
                }
                List<Object> line = new ArrayList<>(List.of(system, measure));
                for (String scope : List.of("ALL", "IS_OA", "WITHOUT_IS_OA")) {
                    List<Object> row = scopes.get(scope);
                    if (row == null) line.addAll(List.of("NA", "NA", "NA"));
                    else line.addAll(row.subList(3, 6));
                }
                comparison.add(line);
            }
        }
        add("ProperNames", List.of("system", "measure", "all_hits", "all_n", "all_pct", "oa_hits",
                "oa_n", "oa_pct", "other_hits", "other_n", "other_pct"), comparison);
        if (systems.size() > 1) add("Rankings", List.of("measure", "scope", "average", "rank", "system", "pct"),
                rankings(means));
    }

    public void add(String name, List<String> header, List<List<Object>> rows) {
        headers.put(name, header);
        data.put(name, rows);
    }

    /** Re-read this iterable for the workbook without retaining millions of detail cells. */
    public void addDetail(String name, List<String> header, Iterable<List<Object>> rows) {
        streamWorkbook = true;
        headers.put(name, header);
        data.put(name, rows);
    }

    /** Keep the complete case ledger separate from the compact matched examples. */
    public void addTsv(String name, List<String> header, Iterable<List<Object>> rows) {
        tsvOnly.add(name);
        headers.put(name, header);
        data.put(name, rows);
    }

    private static List<List<Object>> rankings(List<List<Object>> means) {
        List<List<Object>> result = new ArrayList<>();
        for (String scope : List.of("ALL", "IS_OA", "WITHOUT_IS_OA")) {
            for (String measure : List.of("COVERAGE", "BENCHMARK", "FIRST", "ANY")) {
                for (int index : new int[]{5, 8}) {
                    List<List<Object>> selected = means.stream()
                            .filter(r -> r.get(1).equals(scope) && r.get(2).equals(measure) && r.get(index) instanceof Number)
                            .sorted(Comparator.comparingDouble((List<Object> r) -> ((Number) r.get(index)).doubleValue()).reversed())
                            .collect(Collectors.toList());
                    int rank = 0;
                    for (int i = 0; i < selected.size(); i++) {
                        List<Object> row = selected.get(i);
                        if (i == 0 || !row.get(index).equals(selected.get(i-1).get(index))) rank = i+1;
                        result.add(List.of(measure, scope, index == 5 ? "micro" : "macro", rank, row.get(0), row.get(index)));
                    }
                }
            }
        }
        return result;
    }

    public void sheets(Workbook workbook) {
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        CellStyle header = workbook.createCellStyle();
        header.setFont(font);
        header.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
        header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        for (String name : headers.keySet()) {
            if (tsvOnly.contains(name)) continue;
            Sheet sheet = workbook.createSheet(name);
            List<String> labels = headers.get(name);
            int[] widths = labels.stream().mapToInt(String::length).toArray();
            Row head = sheet.createRow(0);
            for (int i = 0; i < labels.size(); i++) {
                Cell cell = head.createCell(i);
                cell.setCellValue(labels.get(i));
                cell.setCellStyle(header);
            }
            int index = 1;
            for (List<Object> values : data.get(name)) {
                Row row = sheet.createRow(index++);
                for (int i = 0; i < values.size(); i++) {
                    Cell cell = row.createCell(i);
                    Object value = values.get(i);
                    widths[i] = Math.max(widths[i], value.toString().length());
                    if (value instanceof Number) cell.setCellValue(((Number) value).doubleValue());
                    else {
                        String text = value.toString();
                        cell.setCellValue(text.length() <= 32767 ? text : text.substring(0, 32740) + " [full text in TSV]");
                    }
                }
            }
            sheet.createFreezePane(2, 1);
            sheet.setAutoFilter(new CellRangeAddress(0, index-1, 0, labels.size()-1));
            for (int i = 0; i < labels.size(); i++) {
                sheet.setColumnWidth(i, Math.min(16000, (widths[i] + 5) * 256));
            }
        }
    }

    /** Publish derived files independently so interrupted exports can be reconstructed. */
    public void export(Path destination) throws IOException {
        Files.createDirectories(destination);
        for (String name : headers.keySet()) {
            Path target = destination.resolve(name.toLowerCase(Locale.ROOT) + ".tsv");
            boolean exists = Files.exists(target);
            Path tmp = exists ? null : Files.createTempFile(destination, "table-", ".part");
            try (BufferedWriter out = exists ? null : Files.newBufferedWriter(tmp, StandardCharsets.UTF_8);
                 BufferedReader prior = exists ? Files.newBufferedReader(target, StandardCharsets.UTF_8) : null) {
                line(String.join("\t", headers.get(name)), out, prior, target);
                for (List<Object> row : data.get(name)) {
                    line(row.stream().map(v -> v.toString().replace("\t", "\\t").replace("\n", "\\n")
                            .replace("\r", "\\r")).collect(Collectors.joining("\t")), out, prior, target);
                }
                if (prior != null && prior.readLine() != null) throw new IOException("Extra rows: " + target);
            }
            if (!exists) Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
        }
        Path excel = destination.resolve("tables.xlsx");
        if (Files.exists(excel)) return;
        Path tmp = Files.createTempFile(destination, "book-", ".part");
        SXSSFWorkbook streaming = streamWorkbook ? new SXSSFWorkbook(128) : null;
        if (streaming != null) streaming.setCompressTempFiles(true);
        try (Workbook book = streamWorkbook ? streaming : new XSSFWorkbook();
             OutputStream stream = Files.newOutputStream(tmp)) {
            sheets(book);
            book.write(stream);
        } finally {
            if (streaming != null) streaming.dispose();
        }
        Files.move(tmp, excel, StandardCopyOption.ATOMIC_MOVE);
    }

    private static void line(String text, BufferedWriter out, BufferedReader prior, Path target) throws IOException {
        if (prior != null) {
            if (!text.equals(prior.readLine())) throw new IOException("Different table: " + target);
        } else {
            out.write(text);
            out.write('\n');
        }
    }
}
