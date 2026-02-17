package Service;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;

import java.util.ArrayList;
import java.util.List;

public class MAService {

    //TODO: Service to handle trmorph paths, filenames and installations.

    public WordAnalyses AnalyzeWord(String word, IExternalMorphologicalAnalyzer analyzer){
        ArrayList<String> words = new ArrayList<String>();
        words.add(word);
        WordAnalyses[] results = analyzer.Analyze(words);
        return results[0];
    }

    public WordAnalyses[] AnalyzeWords(List<String> words, IExternalMorphologicalAnalyzer analyzer){
        WordAnalyses[] results = analyzer.Analyze(words);
        return results;
    }
}
