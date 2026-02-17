package Wrappers.Zemberek;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import zemberek.morphology.TurkishMorphology;
import zemberek.morphology.analysis.AnalysisCache;
import zemberek.morphology.analysis.AnalysisFormatters;
import zemberek.morphology.analysis.SingleAnalysis;
import java.util.List;

public class ZemberekWrapper implements IExternalMorphologicalAnalyzer {

    private TurkishMorphology _Morphology = null;
    public ZemberekWrapper() {
        Init();
    }

    @Override
    public void Init() {
        _Morphology = TurkishMorphology.createWithDefaults();
        //TurkishMorphology.builder().setCache(new AnalysisCache(new AnalysisCache.Builder()))
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        WordAnalyses[] wordAnalyses = new WordAnalyses[words.size()];
        int i =0;
        for (String word : words) {
            zemberek.morphology.analysis.WordAnalysis wa =  _Morphology.analyze(word);
            WordAnalyses analyze = new WordAnalyses(word);
            analyze.Parses = new WordParse[wa.analysisCount()];
            int j = 0;
            for (SingleAnalysis singleAnalysis : wa.getAnalysisResults()) {
                WordParse parse = new WordParse(AnalysisFormatters.OFLAZER_STYLE.format(singleAnalysis));
                parse.Root = singleAnalysis.getLemmas().get(0);     //getting the first lemma/root.
                analyze.Parses[j] = parse;
                j++;
            }
            wordAnalyses[i] = analyze;
            i++;
        }
        return wordAnalyses;
    }
}
