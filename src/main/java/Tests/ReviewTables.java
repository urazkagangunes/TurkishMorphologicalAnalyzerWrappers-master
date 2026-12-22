package Tests;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Collectors;

/** Pass only systems evaluated on the same physical case IDs. */
public final class ReviewTables {
    private final Map<String, List<String>> headers = new LinkedHashMap<>();
    private final Map<String, List<List<Object>>> data = new LinkedHashMap<>();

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
            Sheet sheet = workbook.createSheet(name);
            List<String> labels = headers.get(name);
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
                    if (value instanceof Number) cell.setCellValue(((Number) value).doubleValue());
                    else cell.setCellValue(value.toString());
                }
            }
            sheet.createFreezePane(2, 1);
            sheet.setAutoFilter(new CellRangeAddress(0, index-1, 0, labels.size()-1));
            for (int i = 0; i < labels.size(); i++) {
                sheet.autoSizeColumn(i);
                sheet.setColumnWidth(i, Math.min(16000, sheet.getColumnWidth(i) + 1100));
            }
        }
    }

    /** Publish derived files independently so interrupted exports can be reconstructed. */
    public void export(Path destination) throws IOException {
        Files.createDirectories(destination);
        for (String name : headers.keySet()) {
            StringBuilder out = new StringBuilder(String.join("\t", headers.get(name))).append('\n');
            for (List<Object> row : data.get(name)) {
                out.append(row.stream().map(v -> v.toString().replace("\t", "\\t").replace("\n", "\\n")
                        .replace("\r", "\\r")).collect(Collectors.joining("\t"))).append('\n');
            }
            Path target = destination.resolve(name.toLowerCase(Locale.ROOT) + ".tsv");
            byte[] content = out.toString().getBytes(StandardCharsets.UTF_8);
            if (Files.exists(target)) {
                if (!Arrays.equals(content, Files.readAllBytes(target))) throw new IOException("Different table: " + target);
                continue;
            }
            Path tmp = Files.createTempFile(destination, "table-", ".part");
            Files.write(tmp, content);
            Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE);
        }
        Path excel = destination.resolve("tables.xlsx");
        if (Files.exists(excel)) return;
        Path tmp = Files.createTempFile(destination, "book-", ".part");
        try (Workbook book = new XSSFWorkbook(); OutputStream stream = Files.newOutputStream(tmp)) {
            sheets(book);
            book.write(stream);
        }
        Files.move(tmp, excel, StandardCopyOption.ATOMIC_MOVE);
    }
}
