package Wrappers;

import java.util.List;

public interface IExternalMorphologicalAnalyzer {

    void Init();
    WordAnalyses[] Analyze(List<String> words);     //TODO: rename to BulkAnalyze?
    //String GetRootWord(WordAnalyses analyze);

}
