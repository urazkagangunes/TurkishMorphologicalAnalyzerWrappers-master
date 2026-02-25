import MorphologicalAnalysis.FsmMorphologicalAnalyzer;
import Service.MAService;
import Wrappers.Dilbaz.DilbazWrapper;
import Wrappers.ITU.ITUWebWrapper;
import Wrappers.TRMorph.TRMorphWrapper;
import Wrappers.*;
import Wrappers.Zemberek.ZemberekWrapper;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.*;

public class MainConsole {

    private static ArrayList<IExternalMorphologicalAnalyzer> generateWrappers() {
        ArrayList<IExternalMorphologicalAnalyzer> wrappers = new ArrayList<>();
        //wrappers.add(new ZemberekWrapper());
        wrappers.add(new DilbazWrapper(new FsmMorphologicalAnalyzer()));
        //wrappers.add(new ITUWebWrapper());
        //wrappers.add(new TRMorphWrapper("/Users/oguzkeremyildiz/IdeaProjects/TurkishMorphologicalAnalyzerWrappers/TRmorph","Gazete.sh"));
        return  wrappers;
    }

    private static void getMorphologicAnalyze(ArrayList<IExternalMorphologicalAnalyzer> wrappers, String word, BufferedWriter outfile, HashSet<String> words) throws IOException {
        MAService maService = new MAService();
        for (IExternalMorphologicalAnalyzer wrapper : wrappers) {
            System.out.println(wrapper.toString());
            WordAnalyses analysis = maService.AnalyzeWord(word, wrapper);
            if (!words.contains(word)) {
                if (analysis.Parses != null) {
                    if (analysis.Parses.length == 0) {
                        System.out.println("No parses found for word: '" + word + "'");
                    } else {
                        outfile.write(analysis.Word);
                        outfile.newLine();
                    }
                } else {
                    System.out.println(analysis.Word + ": " + "N/A");
                }
                System.out.println("------------");
            }
        }
        words.add(word);
    }

    public static void main(String[] args) throws IOException {

        //wrapper
        //IExternalMorphologicalAnalyzer wrapper;
        //IExternalMorphologicalAnalyzer wrapper = new TRMorphWrapper("C:\\PROJECTS\\MLPractices\\Projects\\TRmorph","WinLauncher.bat");
        //wrapper = new ZemberekWrapper();
        //wrapper = new DilbazWrapper(new FsmMorphologicalAnalyzer());
        //wrapper = new SakOfflineWrapper("Resources\\Sak\\BounFreqs.txt-parsed.txt");
        //wrapper = new SakOfflineWrapper("Resources\\Sak\\Cases1-parsed.txt");
        //wrapper = new ITUWebWrapper();
        ArrayList<IExternalMorphologicalAnalyzer> wrappers = generateWrappers();
        HashSet<String> words = new HashSet<>();
        String absolutePath = "C:\\Users\\ASUS\\Desktop\\Tübitak\\Morpholacigal Analyzer\\TurkishMorphologicalAnalyzerWrappers-master\\Datas";
        String fileName = "F_VERB";
        BufferedWriter outfile;
        OutputStreamWriter writer = new OutputStreamWriter(Files.newOutputStream(Paths.get("itu_" + fileName)), StandardCharsets.UTF_8);
        outfile = new BufferedWriter(writer);
        Scanner source = new Scanner(new File(absolutePath + fileName));
        int lineCount = 1;
        while (source.hasNextLine()) {
            String line = source.nextLine();
            System.out.println("Line: " + lineCount);
            try {
                getMorphologicAnalyze(wrappers, line, outfile, words);
            } catch (RuntimeException e) {
                System.out.println(line + " Morfolojik analizi çıkarılamadı.");
            }
            lineCount++;
        }
        outfile.close();
    }

    public static void log(String msg){
        System.out.println(msg);
    }

}
