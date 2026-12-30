package Tests;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.function.ToIntFunction;

/** Identical counts and denominators for the Excel and offline TSV reports. */
public final class BenchmarkReport {
    public static final List<String> HEADER = List.of(
            "system", "group", "n", "covered", "coverage_pct", "multiple", "benchmark_pass", "benchmark_pct",
            "paired", "paired_covered", "first_match", "first_pct", "any_match", "any_pct",
            "first_given_coverage_pct", "any_given_coverage_pct");

    private final Map<String, Counts> groups = new LinkedHashMap<>();

    public void add(String category, BenchmarkScore score) {
        if (BenchmarkScore.hasReference(category) != score.hasReference) {
            throw new IllegalArgumentException("Inconsistent reference for " + category);
        }
        groups.computeIfAbsent(category, k -> new Counts()).add(score);
        groups.computeIfAbsent("ALL", k -> new Counts()).add(score);
        if (!category.equals("IS_OA")) groups.computeIfAbsent("WITHOUT_IS_OA", k -> new Counts()).add(score);
    }

    public List<List<Object>> rows(String system) {
        List<List<Object>> result = new ArrayList<>();
        for (String category : BenchmarkScore.CATEGORIES) {
            if (groups.containsKey(category)) result.add(groups.get(category).row(system, category));
        }
        for (String group : List.of("ALL", "WITHOUT_IS_OA")) {
            if (groups.containsKey(group)) result.add(groups.get(group).row(system, group));
        }
        return result;
    }

    public void writeTsv(String system, Path destination) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(String.join("\t", HEADER));
        for (List<Object> row : rows(system)) {
            lines.add(row.stream().map(Object::toString).collect(Collectors.joining("\t")));
        }
        Files.write(destination, (String.join("\n", lines) + "\n").getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE_NEW);
    }

    public static final List<String> AVERAGES = List.of("system", "scope", "measure", "hits", "eligible",
            "micro_pct", "groups_used", "groups_total", "macro_pct");
    public static final List<String> CANDIDATES = List.of("system", "group", "n", "unparsed", "unparsed_pct",
            "total_candidates", "mean_per_input", "mean_per_covered", "multiple", "multiple_pct",
            "source_missing", "available");

    private enum Measure {
        COVERAGE(c -> c.covered, c -> c.n),
        BENCHMARK(c -> c.pass, c -> c.n),
        FIRST(c -> c.first, c -> c.paired),
        ANY(c -> c.any, c -> c.paired),
        FIRST_GIVEN_COVERAGE(c -> c.first, c -> c.pairedCovered),
        ANY_GIVEN_COVERAGE(c -> c.any, c -> c.pairedCovered);

        final ToIntFunction<Counts> hits, eligible;
        Measure(ToIntFunction<Counts> hits, ToIntFunction<Counts> eligible) {
            this.hits = hits;
            this.eligible = eligible;
        }
    }

    public List<List<Object>> averages(String system) {
        List<List<Object>> result = new ArrayList<>();
        for (String scope : List.of("ALL", "IS_OA", "WITHOUT_IS_OA")) {
            Counts pooled = groups.get(scope);
            if (pooled == null) continue;
            for (Measure m : Measure.values()) {
                double sum = 0;
                int used = 0, total = 0;
                for (String key : BenchmarkScore.CATEGORIES) {
                    if (scope.equals("IS_OA") && !key.equals("IS_OA")) continue;
                    if (scope.equals("WITHOUT_IS_OA") && key.equals("IS_OA")) continue;
                    Counts c = groups.get(key);
                    if (c == null) continue;
                    total++;
                    int d = m.eligible.applyAsInt(c);
                    if (d == 0) continue;
                    sum += (double) m.hits.applyAsInt(c) / d;
                    used++;
                }
                int hits = m.hits.applyAsInt(pooled), eligible = m.eligible.applyAsInt(pooled);
                result.add(List.of(system, scope, m.name(), hits, eligible, pct(hits, eligible), used, total,
                        pct(sum, used)));
            }
        }
        return result;
    }

    public List<List<Object>> candidates(String system) {
        List<List<Object>> result = new ArrayList<>();
        groups.forEach((group, c) -> {
            int available = c.n - c.missing;
            int unparsed = available - c.covered;
            result.add(List.of(system, group, c.n, unparsed, pct(unparsed, available),
                    c.candidates, mean(c.candidates, c.n), mean(c.candidates, c.covered),
                    c.multiple, pct(c.multiple, c.n), c.missing, available));
        });
        return result;
    }

    private static Object mean(long n, int d) {
        if (d == 0) return "NA";
        return Math.round(10000.0 * n / d) / 10000.0;
    }

    private static Object pct(double n, int d) {
        if (d == 0) return "NA";
        return Math.round(1000000.0 * n / d) / 10000.0;
    }

    private static final class Counts {
        long candidates;
        int n, missing, covered, multiple, pass, paired, pairedCovered, first, any;

        void add(BenchmarkScore score) {
            n++;
            if (score.sourceMissing) missing++;
            candidates += score.candidates;
            if (score.candidates > 0) covered++;
            if (score.candidates > 1) multiple++;
            if (score.benchmarkPass) pass++;
            if (!score.hasReference) return;
            paired++;
            if (score.candidates > 0) pairedCovered++;
            if (score.firstMatch) first++;
            if (score.anyMatch) any++;
        }

        List<Object> row(String system, String group) {
            return List.of(system, group, n, covered, pct(covered, n), multiple, pass, pct(pass, n),
                    paired, pairedCovered, first, pct(first, paired), any, pct(any, paired),
                    pct(first, pairedCovered), pct(any, pairedCovered));
        }
    }
}
