import Service.MAService;
import Wrappers.*;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class MainConsole2026Updated {

    private static ArrayList<IExternalMorphologicalAnalyzer> generateWrappers() {
        ArrayList<IExternalMorphologicalAnalyzer> wrappers = new ArrayList<>();

        //wrappers.add(new DilbazWrapper(new FsmMorphologicalAnalyzer())); //3,5 dk
        //wrappers.add(new ZemberekWrapper()); //30sn
        //wrappers.add((new TRMorphWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\TRmorph","WinLauncher.bat")));
        //wrappers.add(new ITUWebWrapper(2000));
        //wrappers.add(new SakOfflineWrapper("Resources\\Sak\\Cases1-parsed.txt"));

        return wrappers;
    }

    // "Class@hash" formatı garanti
    private static String wrapperId(Object wrapper) {
        return wrapper.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(wrapper));
    }

    private static boolean isUnparsed(WordAnalyses analysis) {
        return analysis == null || analysis.Parses == null || analysis.Parses.length == 0;
    }

    private static void processDataset(Path datasetPath,
                                       ArrayList<IExternalMorphologicalAnalyzer> wrappers,
                                       BufferedWriter out,
                                       Set<String> seen) throws IOException {

        MAService maService = new MAService();

        if (!Files.exists(datasetPath)) {
            throw new IOException("Dataset bulunamadı: " + datasetPath.toAbsolutePath());
        }

        try (Scanner sc = new Scanner(datasetPath.toFile(), StandardCharsets.UTF_8.name())) {
            int lineCount = 1;

            while (sc.hasNextLine()) {
                String word = sc.nextLine();
                if (word == null) { lineCount++; continue; }

                word = word.trim();
                if (word.isEmpty()) { lineCount++; continue; }

                for (IExternalMorphologicalAnalyzer wrapper : wrappers) {
                    String wid = wrapperId(wrapper);

                    try {
                        WordAnalyses analysis = maService.AnalyzeWord(word, wrapper);

                        if (isUnparsed(analysis)) {
                            String key = wid + "\t" + word;
                            if (seen.add(key)) {
                                out.write(wid);
                                out.write("\t");
                                out.write(word);
                                out.newLine();
                            }
                        }

                    } catch (RuntimeException ex) {
                        // Wrapper patlarsa bunu da "çözümlenemedi" say
                        String key = wid + "\t" + word;
                        if (seen.add(key)) {
                            out.write(wid);
                            out.write("\t");
                            out.write(word);
                            out.newLine();
                        }
                    }
                }

                lineCount++;
            }
        }
    }

    private static void runOne(Path datasetFile, Path outFile, ArrayList<IExternalMorphologicalAnalyzer> wrappers) throws IOException {
        Files.createDirectories(outFile.getParent());

        Set<String> seen = new HashSet<>();

        try (BufferedWriter out = Files.newBufferedWriter(outFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

            out.write("Wrapper\tWord");
            out.newLine();

            processDataset(datasetFile, wrappers, out, seen);
        }

        System.out.println("Bitti -> " + outFile.toAbsolutePath());
    }

    public static void main(String[] args) throws IOException {

        ArrayList<IExternalMorphologicalAnalyzer> wrappers = generateWrappers();

        // Dataset dosyaların
        Path verbs = Paths.get("Datas", "F_VERB");
        Path nounAdj = Paths.get("Datas", "IS_NOUN_ADJ");

        // Ayrı çıktı dosyaları
        Path outVerb = Paths.get("Datas", "Outputs", "-fiil.tsv");
        Path outNoun = Paths.get("Datas", "Outputs", "-isim.tsv");

        // Ayrı ayrı çalıştır
        runOne(verbs, outVerb, wrappers);
        runOne(nounAdj, outNoun, wrappers);
    }
}
