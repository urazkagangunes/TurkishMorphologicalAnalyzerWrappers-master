import Tests.ReviewTables;
import java.util.*;

/** Each bit refers to a validated workbook row, including repeated spellings. */
final class LlmTables {
    private LlmTables() { }

    static void add(ReviewTables tables, List<PromptSensitivity.Series> runs,
                    Map<String, BitSet> scopes, BitSet references) {
        List<List<Object>> outputs = new ArrayList<>(), benchmark = new ArrayList<>(), roots = new ArrayList<>();
        List<List<Object>> pairs = new ArrayList<>();
        for (Map.Entry<String, BitSet> entry : scopes.entrySet()) {
            String scope = entry.getKey();
            BitSet all = entry.getValue();
            BitSet withRoot = common(all, references);
            for (int i = 0; i < runs.size(); i++) {
                PromptSensitivity.Series run = runs.get(i);
                int n = all.cardinality();
                int valid = count(all, run.validOutputs);
                BitSet analysis = run.hits.get(PromptSensitivity.Measure.COVERAGE);
                int analyzed = count(all, analysis);
                int abstained = count(all, run.hits.get(PromptSensitivity.Measure.ABSTAINED));
                int pass = count(all, run.hits.get(PromptSensitivity.Measure.BENCHMARK));
                int eligible = withRoot.cardinality();
                int rootValid = count(withRoot, run.validOutputs);
                int rootAnalyzed = count(withRoot, analysis);
                int matches = count(withRoot, run.hits.get(PromptSensitivity.Measure.BARE_FORM));
                String prompt = run.condition.name();
                outputs.add(List.of(run.model, prompt, scope, n, valid, n - valid, pct(valid, n),
                        analyzed, pct(analyzed, n), abstained, pct(abstained, n), pct(analyzed, valid)));
                // Only an ANALYSIS can pass the benchmark or match a reference. The numerator
                // stays fixed as the denominator narrows from all inputs to usable analyses.
                benchmark.add(List.of(run.model, prompt, scope, n, pass, pct(pass, n),
                        valid, pct(pass, valid), analyzed, pct(pass, analyzed)));
                roots.add(List.of(run.model, prompt, scope, n, eligible, matches, pct(matches, eligible),
                        rootValid, pct(matches, rootValid), rootAnalyzed, pct(matches, rootAnalyzed)));

                for (int j = i + 1; j < runs.size(); j++) {
                    PromptSensitivity.Series right = runs.get(j);
                    if (run.condition != right.condition || run.model.equals(right.model)) continue;
                    BitSet bothValid = common(common(all, run.validOutputs), right.validOutputs);
                    BitSet bothAnalyzed = common(common(all, analysis), right.hits.get(PromptSensitivity.Measure.COVERAGE));
                    for (Comparison comparison : Comparison.values()) {
                        BitSet population;
                        switch (comparison) {
                            case BARE_FORM: population = withRoot; break;
                            case BENCHMARK_BOTH_VALID: population = bothValid; break;
                            case BENCHMARK_BOTH_ANALYZED: population = bothAnalyzed; break;
                            case BARE_FORM_BOTH_ANALYZED: population = common(bothAnalyzed, withRoot); break;
                            default: population = all;
                        }
                        BitSet leftHits = comparison.hits(run), rightHits = comparison.hits(right);
                        int total = population.cardinality();
                        int left = count(population, leftHits), other = count(population, rightHits);
                        int both = count(common(population, leftHits), rightHits);
                        pairs.add(List.of(prompt, scope, comparison.name(), run.model, right.model, total,
                                left, other, both, left - both, other - both, total - left - other + both,
                                pct(left, total), pct(other, total), pct(other - left, total)));
                    }
                }
            }
        }
        tables.add("LlmOutputs", List.of("model", "condition", "scope", "n", "valid_output", "invalid_output",
                "valid_output_pct", "analysis", "analysis_pct", "abstained", "abstained_pct",
                "analysis_given_valid_pct"), outputs);
        tables.add("LlmBenchmark", List.of("model", "condition", "scope", "n", "benchmark_pass", "benchmark_pct",
                "valid_output_n", "benchmark_given_valid_pct", "analysis_n", "benchmark_given_analysis_pct"), benchmark);
        tables.add("LlmRoots", List.of("model", "condition", "scope", "n", "reference_n", "root_match", "root_pct",
                "valid_with_reference_n", "root_given_valid_pct", "analysis_with_reference_n",
                "root_given_analysis_pct"), roots);
        if (!pairs.isEmpty()) tables.add("ModelPairs", List.of("condition", "scope", "measure", "left_model",
                "right_model", "eligible", "left_yes", "right_yes", "both_yes", "left_only", "right_only",
                "neither", "left_pct", "right_pct", "right_minus_left_pp"), pairs);
    }

    private enum Comparison {
        COMPLETE_JSON(PromptSensitivity.Measure.COMPLETE_JSON), SCHEMA_OK(PromptSensitivity.Measure.SCHEMA_OK),
        VALID_OUTPUT(null), ANALYSIS(PromptSensitivity.Measure.COVERAGE),
        BENCHMARK(PromptSensitivity.Measure.BENCHMARK), BARE_FORM(PromptSensitivity.Measure.BARE_FORM),
        BENCHMARK_BOTH_VALID(PromptSensitivity.Measure.BENCHMARK),
        BENCHMARK_BOTH_ANALYZED(PromptSensitivity.Measure.BENCHMARK),
        BARE_FORM_BOTH_ANALYZED(PromptSensitivity.Measure.BARE_FORM);

        final PromptSensitivity.Measure measure;
        Comparison(PromptSensitivity.Measure measure) { this.measure = measure; }

        BitSet hits(PromptSensitivity.Series run) {
            return this == VALID_OUTPUT ? run.validOutputs : run.hits.get(measure);
        }
    }

    private static int count(BitSet population, BitSet hits) {
        return PromptSensitivity.intersection(population, hits);
    }

    private static BitSet common(BitSet a, BitSet b) {
        BitSet result = (BitSet) a.clone();
        result.and(b);
        return result;
    }

    private static Object pct(int n, int d) {
        return d == 0 ? "NA" : Math.round(1000000.0 * n / d) / 10000.0;
    }
}
