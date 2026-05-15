package Batch;

import Dictionary.TurkishWordComparator;
import Dictionary.TxtDictionary;
import MorphologicalAnalysis.FsmMorphologicalAnalyzer;
import Wrappers.Dilbaz.DilbazWrapper;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.TRMorph.TRMorphWrapper;
import Wrappers.Zemberek.ZemberekWrapper;
import org.apache.commons.lang3.time.DurationFormatUtils;
import Wrappers.GoogleAnalyzer.GoogleAnalyzerWrapper;

import java.time.Duration;
import java.time.Instant;

public class MAWrapperMain {

    //public static void main(String[] args) throws Exception {
        // Corpus name maps to <ResourcesRoot>\Corpus\<name>.cor.
        // Available files in C:\Projects\MLPractices\RESOURCES\Corpus include:
        //   GazeteYuzBinLCNP.cor, TRCorpora2BirMilyonLCNPS2SH.cor, TRWikiCorporaLCNPS2.cor, ...
//        AnalyzeCorpus("GazeteYuzBinLCNP", "Zemberek", 100000);
        //AnalyzeCorpus("BounWebCorpus","Dilbaz2",100000);   //100000
        //AnalyzeCorpus("BounWebCorpus","TRMorph",5000);   //100000       //TRMorph JRE sürekli hata veriyor. FS üzerinden deniyorum.

        //AnalyzeCorpus("Milliyet","Dilbaz2",10000);
       // AnalyzeCorpus("Milliyet","Zemberek",10000);

//        AnalyzeCorpus("GazeteYuzBinLCNP", "Dilbaz2", 10000);
        //AnalyzeCorpus("GazeteYuzBinLCNP","Zemberek",10000);
    //}

    public static void main(String[] args) throws Exception {
        String[] corpora = {"bounwebcorpus"};
        String[] analyzers = {"Dilbaz2"};

        for (String corpus : corpora) {
            for (String analyzer : analyzers) {
                int batchSize;

                if (analyzer.equalsIgnoreCase("Google")) {
                    batchSize = 1000;
                } else if (analyzer.equalsIgnoreCase("TRMorph")) {
                    batchSize = 5000;
                } else {
                    batchSize = 10000;
                }

                AnalyzeCorpus(corpus, analyzer, batchSize);
            }
        }
    }

    public static void AnalyzeCorpus(String corpusName, String maName, int batchSize) throws Exception {
        System.out.println("Analyzer: " + maName + ", corpus: " + corpusName + ", batch size: " + batchSize);
        Instant wholeBegin = Instant.now();
        IExternalMorphologicalAnalyzer ma = createMA(maName);

        BatchMA batchMA = new BatchMA(batchSize);
        batchMA.Logger = new ConsoleLogger();
        batchMA.Analyze(corpusName, ma);

        Instant wholeEnd = Instant.now();
        Duration wholeDuration = Duration.between(wholeBegin, wholeEnd);
        System.out.println("");
        System.out.println("Total elapsed: " + DurationFormatUtils.formatDuration(wholeDuration.toMillis(), "HH:mm:ss", true));
    }

    public static IExternalMorphologicalAnalyzer createMA(String maName) {
        switch (maName.toLowerCase()) {
            case "dilbaz":
                // turkish_dictionary.txt and turkish_finite_state_machine.xml are bundled
                // as classpath resources inside Dictionary / MorphologicalAnalysis jars.
                TxtDictionary lexicon = new TxtDictionary(new TurkishWordComparator());
                FsmMorphologicalAnalyzer dilbazAnalyzer = new FsmMorphologicalAnalyzer("turkish_finite_state_machine.xml", lexicon, 100000000);
                return new DilbazWrapper(dilbazAnalyzer);
            case "dilbaz2":
                TxtDictionary lexicon2 = new TxtDictionary(new TurkishWordComparator());
                FsmMorphologicalAnalyzer2 myDilbazAnalyzer = new FsmMorphologicalAnalyzer2("turkish_finite_state_machine.xml", lexicon2, 100000000);
                return new MyDilbazWrapper(myDilbazAnalyzer);
            case "zemberek":
                return new ZemberekWrapper();
            case "trmorph":
                return new TRMorphWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\TRmorph","WinLauncher.bat");
            case "google":
                return new GoogleAnalyzerWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\GoogleAnalyzer", "GoogleLauncher.bat");
        }
        throw new RuntimeException("No ma found with the name " + maName);
    }
}