package Wrappers;

public class WordAnalyses {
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
