import Wrappers.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class MainConsoleForMorTurGoogle {

    // Debug için 3000 iyi. Sonra hız için 20000 / 50000 deneyebilirsin.
    private static final int BATCH_SIZE = 35000;

    private static ArrayList<IExternalMorphologicalAnalyzer> generateWrappers() {
        ArrayList<IExternalMorphologicalAnalyzer> wrappers = new ArrayList<>();

        //wrappers.add(new Wrappers.MorTur.MorTurWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\MorTur", "MorTurLauncher.bat"));
        wrappers.add(new Wrappers.GoogleAnalyzer.GoogleAnalyzerWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\GoogleAnalyzer", "GoogleLauncher.bat"));

        return wrappers;
    }

    private static String wrapperId(Object wrapper) {
        return wrapper.getClass().getName() + "@" + Integer.toHexString(System.identityHashCode(wrapper));
    }

    private static boolean isUnparsed(WordAnalyses analysis) {
        return analysis == null || analysis.Parses == null || analysis.Parses.length == 0;
    }

    private static long processBatch(List<String> batch,
                                     ArrayList<IExternalMorphologicalAnalyzer> wrappers,
                                     Map<IExternalMorphologicalAnalyzer, String> widMap,
                                     BufferedWriter out) throws IOException {

        long batchUnparsed = 0;

        for (IExternalMorphologicalAnalyzer wrapper : wrappers) {
            String wid = widMap.get(wrapper);

            WordAnalyses[] analyses;
            try {
                System.out.println("   -> Analyze START: " + wid + " | batchSize=" + batch.size());
                long t0 = System.currentTimeMillis();

                analyses = wrapper.Analyze(batch);

                long t1 = System.currentTimeMillis();
                System.out.println("   <- Analyze END  : " + wid + " | ms=" + (t1 - t0));

                if (analyses == null || analyses.length != batch.size()) {
                    System.out.println("   !! Analyze returned null or wrong length. expected=" +
                            batch.size() + " got=" + (analyses == null ? "null" : analyses.length));
                    analyses = new WordAnalyses[batch.size()];
                }

            } catch (RuntimeException ex) {
                System.out.println("   !! Analyze CRASH: " + wid + " | " + ex.getMessage());
                analyses = new WordAnalyses[batch.size()];
            }

            for (int i = 0; i < batch.size(); i++) {
                String w = batch.get(i);
                WordAnalyses wa = analyses[i];

                if (isUnparsed(wa)) {
                    out.write(wid);
                    out.write("\t");
                    out.write(w);
                    out.newLine();
                    batchUnparsed++;
                }
            }
        }

        return batchUnparsed;
    }

    private static void processDataset(Path datasetPath,
                                       ArrayList<IExternalMorphologicalAnalyzer> wrappers,
                                       BufferedWriter out) throws IOException {

        if (!Files.exists(datasetPath)) {
            throw new IOException("Dataset bulunamadı: " + datasetPath.toAbsolutePath());
        }

        Map<IExternalMorphologicalAnalyzer, String> widMap = new HashMap<>();
        for (IExternalMorphologicalAnalyzer w : wrappers) {
            w.Init();
            widMap.put(w, wrapperId(w));
        }

        List<String> batch = new ArrayList<>(BATCH_SIZE);

        long total = 0;
        long totalUnparsed = 0;

        try (BufferedReader br = Files.newBufferedReader(datasetPath, StandardCharsets.UTF_8)) {
            String line;

            while ((line = br.readLine()) != null) {
                String word = line.trim();
                if (word.isEmpty()) continue;

                batch.add(word);
                total++;

                if (batch.size() >= BATCH_SIZE) {
                    long t0 = System.currentTimeMillis();
                    System.out.println("==> Batch START | total=" + total + " | batchSize=" + batch.size());

                    long added = processBatch(batch, wrappers, widMap, out);
                    totalUnparsed += added;

                    long t1 = System.currentTimeMillis();
                    System.out.println("<== Batch END   | total=" + total +
                            " | +unparsed=" + added +
                            " | totalUnparsed=" + totalUnparsed +
                            " | ms=" + (t1 - t0));

                    out.flush();
                    batch.clear();
                }
            }
        }

        if (!batch.isEmpty()) {
            long t0 = System.currentTimeMillis();
            System.out.println("==> LAST Batch START | total=" + total + " | batchSize=" + batch.size());

            long added = processBatch(batch, wrappers, widMap, out);
            totalUnparsed += added;

            long t1 = System.currentTimeMillis();
            System.out.println("<== LAST Batch END   | total=" + total +
                    " | +unparsed=" + added +
                    " | totalUnparsed=" + totalUnparsed +
                    " | ms=" + (t1 - t0));

            out.flush();
            batch.clear();
        }

        System.out.println("TOPLAM Okunan: " + total + " | TOPLAM Unparsed: " + totalUnparsed);
    }

    private static void runOne(Path datasetFile, Path outFile, ArrayList<IExternalMorphologicalAnalyzer> wrappers)
            throws IOException {

        Files.createDirectories(outFile.getParent());

        try (BufferedWriter out = Files.newBufferedWriter(outFile, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {

            out.write("Wrapper\tWord");
            out.newLine();
            out.flush();

            processDataset(datasetFile, wrappers, out);
        }

        System.out.println("Bitti -> " + outFile.toAbsolutePath());
    }

    public static void main(String[] args) throws IOException {

        ArrayList<IExternalMorphologicalAnalyzer> wrappers = generateWrappers();

        Path verbs = Paths.get("Datas", "F_VERB");
        Path nounAdj = Paths.get("Datas", "IS_NOUN_ADJ");

        Path outVerb = Paths.get("Datas", "Outputs", "google-fiil.tsv");
        Path outNoun = Paths.get("Datas", "Outputs", "google-isim.tsv");

        runOne(verbs, outVerb, wrappers);
        runOne(nounAdj, outNoun, wrappers);
    }
}