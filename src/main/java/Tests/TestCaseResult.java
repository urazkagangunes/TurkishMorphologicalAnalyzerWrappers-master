package Tests;

import Wrappers.WordAnalyses;

public class TestCaseResult {

    public TestCase Case;

    public BenchmarkScore Score;
    public boolean Success;
    public WordAnalyses Analysis;

    public TestCaseResult(boolean success) {
        //RawExpr = rawExpr;
        Success = success;
    }
    public TestCaseResult() {
    }
}
