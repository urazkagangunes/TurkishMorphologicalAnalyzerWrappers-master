package Wrappers.Dilbaz;

import MorphologicalAnalysis.FsmMorphologicalAnalyzer;
import MorphologicalAnalysis.FsmParse;
import MorphologicalAnalysis.FsmParseList;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;

import java.awt.print.Paper;
import java.text.ParseException;
import java.util.List;

public class DilbazWrapper implements IExternalMorphologicalAnalyzer {

    private FsmMorphologicalAnalyzer Analyzer;

    public DilbazWrapper(FsmMorphologicalAnalyzer analyzer) {
        Analyzer = analyzer;
    }

    @Override
    public void Init() {
        //
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        WordAnalyses[] analyses = new WordAnalyses[words.size()];

        int wordIndex = 0;
        for (String word : words) {
            FsmParseList parseList = Analyzer.morphologicalAnalysis(word);
            WordParse[] parses = new WordParse[parseList.size()];
            for (int i = 0; i < parseList.size(); i++) {
                FsmParse fsmParse = parseList.getFsmParse(i);
                String expr = fsmParse.toString();
                WordParse parse = new WordParse(expr);
                parse.Root = fsmParse.getWord().getName();
                parses[i] = parse;
            }
            WordAnalyses analyze = new WordAnalyses(word,parses);
            analyze.OriginalObj = parseList;
            analyses[wordIndex] = analyze;
            wordIndex++;
        }
        return analyses;
    }

}
