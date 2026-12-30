import Tests.BenchmarkScore;
import Tests.LlamaParseOnlyRunner.Input;
import Tests.ReviewTables;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Prediction;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Status;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static Wrappers.LlamaTurkish.MorphologyPrompt.*;

/** Paired comparisons of fixed demonstration sets. Every bit indexes a verified workbook row. */
final class PromptSensitivity {
    private static final String NA = "NA";
    private static final List<MorphologyPrompt> ONE = List.of(ONE_A, ONE_B, ONE_C);
    private static final List<MorphologyPrompt> FEW = List.of(FEW_A, FEW_B, FEW_C);
    enum Measure { COVERAGE, BENCHMARK, BARE_FORM, COMPLETE_JSON, SCHEMA_OK, ABSTAINED }

    static final class Series {
        final String model;
        final MorphologyPrompt condition;
        final JsonObject settings = new JsonObject();
        final List<Input> inputs = new ArrayList<>();
        final List<Status> statuses = new ArrayList<>();
        final List<String> roots = new ArrayList<>();
        final EnumMap<Measure, BitSet> hits = new EnumMap<>(Measure.class);
        final BitSet validOutputs = new BitSet();

        Series(String model, MorphologyPrompt condition, JsonObject meta) {
            this.model = model;
            this.condition = condition;
            // The adapter already validated each condition's complete request against its template.
            for (String key : List.of("sha256", "digest", "ollama", "template", "parameters", "system", "details")) {
                if (meta.has(key)) settings.add(key, meta.get(key));
            }
            for (Measure measure : Measure.values()) hits.put(measure, new BitSet());
        }

        void add(Input input, Prediction prediction, BenchmarkScore score) {
            int i = inputs.size();
            inputs.add(input);
            statuses.add(prediction.status);
            roots.add(prediction.root == null ? NA : prediction.root);
            boolean valid = prediction.status == Status.ANALYSIS || prediction.status == Status.ABSTAINED;
            validOutputs.set(i, valid);
            boolean schema = valid || prediction.status == Status.INVALID_EXPRESSION;
            hits.get(Measure.COVERAGE).set(i, score.candidates > 0);
            hits.get(Measure.BENCHMARK).set(i, score.benchmarkPass);
            hits.get(Measure.BARE_FORM).set(i, score.firstMatch);
            hits.get(Measure.COMPLETE_JSON).set(i, schema || prediction.status == Status.INVALID_SCHEMA);
            hits.get(Measure.SCHEMA_OK).set(i, schema);
            hits.get(Measure.ABSTAINED).set(i, prediction.status == Status.ABSTAINED);
        }
    }

    private final EnumMap<MorphologyPrompt, Series> conditions = new EnumMap<>(MorphologyPrompt.class);
    private final Map<String, BitSet> scopes = new LinkedHashMap<>();
    private final BitSet paired = new BitSet();
    private final Series base;

    private PromptSensitivity(Series base) {
        this.base = base;
        for (int i = 0; i < base.inputs.size(); i++) {
            String group = base.inputs.get(i).CategoryID;
            scopes.computeIfAbsent("ALL", k -> new BitSet()).set(i);
            if (!group.equals("IS_OA")) scopes.computeIfAbsent("WITHOUT_IS_OA", k -> new BitSet()).set(i);
            scopes.computeIfAbsent(group, k -> new BitSet()).set(i);
            if (BenchmarkScore.hasReference(group)) paired.set(i);
        }
    }

    private void include(Series other) throws IOException {
        if (conditions.put(other.condition, other) != null) throw new IOException("Repeated condition: " + other.condition);
        if (!base.settings.equals(other.settings)) throw new IOException("Incompatible model or runtime: " + base.model);
    }

    private void checkInputs(Series other) throws IOException {
        if (!Objects.equals(base.settings.get("sha256"), other.settings.get("sha256"))) {
            throw new IOException("Different benchmark files across LLM conditions");
        }
        if (other.inputs.size() != base.inputs.size()) throw new IOException("Different case counts: " + base.model);
        for (int i = 0; i < base.inputs.size(); i++) {
            Input x = base.inputs.get(i), y = other.inputs.get(i);
            if (!x.id.equals(y.id) || !x.token.equals(y.token) || !x.Column1.equals(y.Column1)) {
                throw new IOException("Different input or reference at " + x.id);
            }
        }
    }

    static void addTables(ReviewTables tables, List<Series> series) throws IOException {
        if (series.isEmpty()) return;
        Map<String, PromptSensitivity> models = new TreeMap<>();
        for (Series s : series) models.computeIfAbsent(s.model, k -> new PromptSensitivity(s)).include(s);
        PromptSensitivity common = models.values().iterator().next();
        for (Series s : series) common.checkInputs(s);
        List<Series> ordered = models.values().stream().flatMap(m -> m.conditions.values().stream())
                .collect(Collectors.toList());
        LlmTables.add(tables, ordered, common.scopes, common.paired);
        List<List<Object>> design = new ArrayList<>(), sensitivity = new ArrayList<>();
        List<List<Object>> changes = new ArrayList<>(), macro = new ArrayList<>(), names = new ArrayList<>();
        for (PromptSensitivity model : models.values()) {
            for (List<MorphologyPrompt> sets : List.of(ONE, FEW)) {
                String family = sets == ONE ? "ONE" : "FEW";
                String missing = sets.stream().filter(p -> !model.conditions.containsKey(p))
                        .map(Enum::name).collect(Collectors.joining(","));
                design.add(List.of(model.base.model, family, model.conditions.containsKey(ZERO),
                        missing.isEmpty() ? "COMPLETE" : "INCOMPLETE", missing.isEmpty() ? "-" : missing,
                        model.base.settings.has("digest") ? "RECORDED" : "UNRECORDED"));
                if (missing.isEmpty()) model.summarize(sets, family, sensitivity, macro);
            }
            model.compare(changes, names);
        }
        tables.add("PromptSets", List.of("model", "shots", "has_zero", "triplet", "missing", "model_digest"), design);
        if (!sensitivity.isEmpty()) {
            tables.add("Sensitivity", List.of("model", "shots", "scope", "measure", "eligible",
                    "zero_yes", "a_yes", "b_yes", "c_yes", "zero_pct", "a_pct", "b_pct", "c_pct",
                    "mean_pct", "sd_pp", "min_pct", "max_pct", "range_pp",
                    "all_yes", "all_no", "changed", "changed_pct"), sensitivity);
            tables.add("PromptMacro", List.of("model", "shots", "scope", "measure", "categories",
                    "zero_pct", "a_pct", "b_pct", "c_pct", "mean_pct", "sd_pp", "min_pct", "max_pct", "range_pp"), macro);
        }
        if (!changes.isEmpty()) {
            tables.add("PairedChanges", List.of("model", "from", "to", "scope", "measure", "eligible",
                    "both_yes", "both_no", "gained", "lost", "net", "delta_pp"), changes);
            if (!names.isEmpty()) tables.add("NameEffect", List.of("model", "from", "to", "measure",
                    "all_n", "oa_n", "other_n", "all_net", "oa_net", "other_net", "all_delta_pp",
                    "oa_delta_pp", "other_delta_pp", "oa_share_of_net_pct", "direction_reversal"), names);
            tables.addDetail("PromptCases", caseHeader(), () -> models.values().stream()
                    .filter(m -> m.conditions.size() > 1)
                    .flatMap(m -> IntStream.range(0, m.base.inputs.size()).mapToObj(m::caseRow)).iterator());
        }
    }

    private BitSet eligible(String scope, Measure measure) {
        BitSet result = (BitSet) scopes.get(scope).clone();
        if (measure == Measure.BARE_FORM) result.and(paired);
        return result;
    }

    static int intersection(BitSet population, BitSet hits) {
        BitSet match = (BitSet) population.clone();
        match.and(hits);
        return match.cardinality();
    }

    private static double rounded(double value) {
        return Math.round(value * 10000.0) / 10000.0;
    }

    // Display ZERO separately. The descriptive population SD uses the three unrounded A/B/C rates.
    private void statistics(List<Object> row, double[] totals, int denominator) {
        if (denominator == 0) {
            row.addAll(Collections.nCopies(9, NA));
            return;
        }
        double a = 100 * totals[1] / denominator, b = 100 * totals[2] / denominator, c = 100 * totals[3] / denominator;
        double mean = (a + b + c) / 3;
        double sd = Math.sqrt(((a-mean)*(a-mean) + (b-mean)*(b-mean) + (c-mean)*(c-mean)) / 3);
        double min = Math.min(a, Math.min(b, c)), max = Math.max(a, Math.max(b, c));
        row.add(conditions.containsKey(ZERO) ? rounded(100 * totals[0] / denominator) : NA);
        row.addAll(List.of(rounded(a), rounded(b), rounded(c), rounded(mean), rounded(sd),
                rounded(min), rounded(max), rounded(max-min)));
    }

    private void summarize(List<MorphologyPrompt> sets, String family, List<List<Object>> out,
                           List<List<Object>> macro) {
        for (Measure m : Measure.values()) {
            BitSet a = conditions.get(sets.get(0)).hits.get(m);
            BitSet b = conditions.get(sets.get(1)).hits.get(m);
            BitSet c = conditions.get(sets.get(2)).hits.get(m);
            BitSet all = (BitSet) a.clone(), any = (BitSet) a.clone();
            all.and(b);
            all.and(c);
            any.or(b);
            any.or(c);
            Map<String, double[]> rates = new LinkedHashMap<>();
            for (String scope : scopes.keySet()) {
                BitSet eligible = eligible(scope, m);
                int n = eligible.cardinality();
                List<Object> row = new ArrayList<>(List.of(base.model, family, scope, m.name(), n));
                if (n == 0) {
                    row.addAll(Collections.nCopies(17, NA));
                } else {
                    int zero = conditions.containsKey(ZERO) ? intersection(eligible, conditions.get(ZERO).hits.get(m)) : 0;
                    int ha = intersection(eligible, a), hb = intersection(eligible, b), hc = intersection(eligible, c);
                    row.addAll(List.of(conditions.containsKey(ZERO) ? zero : NA, ha, hb, hc));
                    double[] hits = {zero, ha, hb, hc};
                    statistics(row, hits, n);
                    int yes = intersection(eligible, all), no = n - intersection(eligible, any);
                    int changed = n - yes - no;
                    row.addAll(List.of(yes, no, changed, rounded(100.0 * changed / n)));
                    if (BenchmarkScore.CATEGORIES.contains(scope)) {
                        for (int i = 0; i < hits.length; i++) hits[i] /= n;
                        rates.put(scope, hits);
                    }
                }
                out.add(row);
            }
            for (String scope : List.of("ALL", "WITHOUT_IS_OA")) {
                int k = 0;
                double[] sums = new double[4];
                for (Map.Entry<String, double[]> category : rates.entrySet()) {
                    if (scope.equals("WITHOUT_IS_OA") && category.getKey().equals("IS_OA")) continue;
                    k++;
                    for (int i = 0; i < sums.length; i++) sums[i] += category.getValue()[i];
                }
                List<Object> row = new ArrayList<>(List.of(base.model, family, scope, m.name(), k));
                statistics(row, sums, k);
                macro.add(row);
            }
        }
    }

    private void compare(List<List<Object>> out, List<List<Object>> names) {
        for (List<MorphologyPrompt> sets : List.of(ONE, FEW)) {
            for (int i = 0; i < sets.size(); i++) {
                pair(ZERO, sets.get(i), out, names);
                for (int j = i+1; j < sets.size(); j++) pair(sets.get(i), sets.get(j), out, names);
            }
        }
        for (int i = 0; i < ONE.size(); i++) pair(ONE.get(i), FEW.get(i), out, names);
    }

    private void pair(MorphologyPrompt from, MorphologyPrompt to, List<List<Object>> out, List<List<Object>> names) {
        if (!conditions.containsKey(from) || !conditions.containsKey(to)) return;
        for (Measure m : Measure.values()) {
            BitSet x = conditions.get(from).hits.get(m), y = conditions.get(to).hits.get(m);
            BitSet both = (BitSet) x.clone();
            both.and(y);
            if ((m == Measure.COVERAGE || m == Measure.BENCHMARK)
                    && scopes.containsKey("IS_OA") && scopes.containsKey("WITHOUT_IS_OA")) {
                BitSet oa = scopes.get("IS_OA");
                int n = base.inputs.size(), nameCount = oa.cardinality(), otherCount = n - nameCount;
                int net = y.cardinality() - x.cardinality();
                int nameNet = intersection(oa, y) - intersection(oa, x), otherNet = net - nameNet;
                names.add(List.of(base.model, from.name(), to.name(), m.name(), n, nameCount, otherCount,
                        net, nameNet, otherNet, rounded(100.0 * net / n), rounded(100.0 * nameNet / nameCount),
                        rounded(100.0 * otherNet / otherCount), net == 0 ? NA : rounded(100.0 * nameNet / net),
                        (long) net * otherNet < 0));
            }
            for (String scope : scopes.keySet()) {
                BitSet population = eligible(scope, m);
                int n = population.cardinality();
                List<Object> row = new ArrayList<>(List.of(base.model, from.name(), to.name(), scope, m.name(), n));
                if (n == 0) row.addAll(Collections.nCopies(6, NA));
                else {
                    int yes = intersection(population, both);
                    int gained = intersection(population, y) - yes, lost = intersection(population, x) - yes;
                    row.addAll(List.of(yes, n - yes - gained - lost, gained, lost, gained - lost,
                            rounded(100.0 * (gained - lost) / n)));
                }
                out.add(row);
            }
        }
    }

    private static final List<Measure> PRIMARY = List.of(Measure.COVERAGE, Measure.BENCHMARK, Measure.BARE_FORM);

    private static List<String> caseHeader() {
        List<String> columns = new ArrayList<>(List.of("model", "case_id", "group", "token", "reference"));
        for (List<MorphologyPrompt> sets : List.of(ONE, FEW)) {
            for (Measure m : PRIMARY) columns.add((sets == ONE ? "ONE_" : "FEW_") + m.name() + "_pattern");
        }
        for (MorphologyPrompt p : MorphologyPrompt.values()) {
            columns.add(p.name() + "_status");
            columns.add(p.name() + "_root");
            for (Measure m : PRIMARY) columns.add(p.name() + "_" + m.name());
        }
        return columns;
    }

    private List<Object> caseRow(int i) {
        Input input = base.inputs.get(i);
        List<Object> row = new ArrayList<>(List.of(base.model, input.id, input.CategoryID, input.token,
                paired.get(i) ? input.Column1 : NA));
        for (List<MorphologyPrompt> sets : List.of(ONE, FEW)) {
            for (Measure m : PRIMARY) {
                if (!conditions.keySet().containsAll(sets) || m == Measure.BARE_FORM && !paired.get(i)) {
                    row.add(NA);
                    continue;
                }
                int count = 0;
                for (MorphologyPrompt p : sets) if (conditions.get(p).hits.get(m).get(i)) count++;
                row.add(count == 3 ? "ALL_PASS" : count == 0 ? "ALL_FAIL" : "MIXED");
            }
        }
        for (MorphologyPrompt p : MorphologyPrompt.values()) {
            Series s = conditions.get(p);
            if (s == null) {
                row.addAll(Collections.nCopies(5, NA));
                continue;
            }
            row.add(s.statuses.get(i).name());
            row.add(s.roots.get(i));
            for (Measure m : PRIMARY) {
                if (m == Measure.BARE_FORM && !paired.get(i)) row.add(NA);
                else row.add(s.hits.get(m).get(i) ? 1 : 0);
            }
        }
        return row;
    }
}
