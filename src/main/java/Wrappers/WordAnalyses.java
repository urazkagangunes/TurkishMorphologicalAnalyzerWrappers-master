package Wrappers;

public class WordAnalyses {
    public enum Status { ANALYSIS, EMPTY, UNKNOWN, SOURCE_MISSING }
    private Status explicitStatus;

    public Status status() {
        if (explicitStatus != null) return explicitStatus;
        return Parses != null && Parses.length > 0 ? Status.ANALYSIS : Status.EMPTY;
    }

    public static WordAnalyses noResult(String word, Status status, String raw) {
        if (status == null || status == Status.ANALYSIS) throw new IllegalArgumentException("Missing candidates");
        WordAnalyses record = new WordAnalyses(word, new WordParse[0]);
        record.explicitStatus = status;
        record.RawExpression = raw;
        return record;
    }

    public Object OriginalObj;
    public String RawExpression;

    public String Word;
    public WordParse[] Parses;

    public WordAnalyses(String word, WordParse[] parses) {
        Word = word;
        Parses = parses;
    }
    public WordAnalyses(String word) {
        Word = word;
    }
}
