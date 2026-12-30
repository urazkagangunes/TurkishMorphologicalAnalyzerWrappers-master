package Wrappers;

import java.util.List;

public interface IExternalMorphologicalAnalyzer extends AutoCloseable {

    @Override default void close() { }

    default String systemName() {
        return getClass().getSimpleName();
    }

    void Init();
    WordAnalyses[] Analyze(List<String> words);     //TODO: rename to BulkAnalyze?
    //String GetRootWord(WordAnalyses analyze);

}
