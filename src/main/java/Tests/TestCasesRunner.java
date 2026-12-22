package Tests;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import com.google.common.collect.ArrayTable;
import com.google.common.collect.Table;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

public class TestCasesRunner {
    public Hashtable<String, ArrayList<TestCase>> TestCases = new Hashtable<>();
    public String FilePath;

    public TestCasesRunner(String filePath) {
        FilePath = filePath;
    }

    public void RunCases() throws IOException {
        LoadCases();
    }

    public void LoadCases() throws IOException {
        TestCases.clear();
        for (TestCase input : new LlamaParseOnlyRunner(FilePath).loadInputs()) {
            TestCases.computeIfAbsent(input.CategoryID, k -> new ArrayList<>()).add(input);
        }
    }

    public Table<String, String, TestCaseResult> RunCase(String categoryName,
            List<IExternalMorphologicalAnalyzer> analyzers) throws IOException {
        if (TestCases.isEmpty()) LoadCases();
        ArrayList<TestCase> cases = TestCases.get(categoryName);
        if (cases == null) throw new IllegalArgumentException("Missing category: " + categoryName);
        List<String> rows = cases.stream().map(TestCase::getCaseName).collect(Collectors.toList());
        List<String> columns = analyzers.stream().map(IExternalMorphologicalAnalyzer::systemName)
                .collect(Collectors.toList());
        Table<String, String, TestCaseResult> table = ArrayTable.create(rows, columns);
        for (IExternalMorphologicalAnalyzer analyzer : analyzers) {
            for (TestCaseResult result : evaluate(analyzer, cases, BenchmarkScore::token, BenchmarkScore::evaluate)) {
                table.put(result.Case.getCaseName(), analyzer.systemName(), result);
            }
        }
        return table;
    }

    // Retain the public entry point for callers supplying their own selectors.
    public TestCaseResult[] RunOracleForCategory(IExternalMorphologicalAnalyzer analyzer,
            ArrayList<TestCase> cases, Function<TestCase, String> token, Function<TestCase, String> reference,
            int tolerance) {
        return evaluate(analyzer, cases, token, (input, analysis) -> new BenchmarkScore(analysis,
                reference == null ? null : reference.apply(input), tolerance));
    }

    private TestCaseResult[] evaluate(IExternalMorphologicalAnalyzer analyzer, List<TestCase> cases,
            Function<TestCase, String> token,
            java.util.function.BiFunction<TestCase, WordAnalyses, BenchmarkScore> scorer) {
        WordAnalyses[] analyses = analyzer.Analyze(cases.stream().map(token).collect(Collectors.toList()));
        if (analyses == null || analyses.length != cases.size()) {
            throw new IllegalStateException(analyzer.systemName() + " must return one result per input");
        }
        TestCaseResult[] results = new TestCaseResult[cases.size()];
        for (int i = 0; i < cases.size(); i++) {
            TestCaseResult result = new TestCaseResult();
            result.Case = cases.get(i);
            result.Analysis = analyses[i];
            result.Score = scorer.apply(result.Case, result.Analysis);
            result.Success = result.Score.benchmarkPass;
            results[i] = result;
        }
        return results;
    }
}
