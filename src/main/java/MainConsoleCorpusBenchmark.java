import Service.MAService;
import MorphologicalAnalysis.FsmMorphologicalAnalyzer;
import Wrappers.Dilbaz.DilbazWrapper;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.TRMorph.TRMorphWrapper;
import Wrappers.WordAnalyses;
import Wrappers.Zemberek.ZemberekWrapper;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class MainConsoleCorpusBenchmark {

    private static final int BATCH_SIZE = 20000;

    private static ArrayList<IExternalMorphologicalAnalyzer> generateWrappers() {
        ArrayList<IExternalMorphologicalAnalyzer> wrappers = new ArrayList<>();

        wrappers.add(new DilbazWrapper(new FsmMorphologicalAnalyzer()));
        wrappers.add(new ZemberekWrapper());
        //wrappers.add(new Wrappers.GoogleAnalyzer.GoogleAnalyzerWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\GoogleAnalyzer", "GoogleLauncher.bat"));
        //wrappers.add(new TRMorphWrapper("C:\\Users\\ASUS\\Desktop\\Tübitak\\TRmorph", "WinLauncher.bat"));

        return wrappers;
    }

    private static String wrapperLabel(IExternalMorphologicalAnalyzer wrapper) {
        if (wrapper instanceof DilbazWrapper) return "Dilbaz";
        if (wrapper instanceof ZemberekWrapper) return "Zemberek";
        //if (wrapper instanceof Wrappers.GoogleAnalyzer.GoogleAnalyzerWrapper) return "Google";
        //if (wrapper instanceof TRMorphWrapper) return "TRMorph";
        return wrapper.getClass().getSimpleName();
    }

    private static boolean isUnparsed(WordAnalyses analysis) {
        return analysis == null || analysis.Parses == null || analysis.Parses.length == 0;
    }

    private static int parseCount(WordAnalyses analysis) {
        if (analysis == null || analysis.Parses == null) return 0;
        return analysis.Parses.length;
    }

    private static class WrapperStats {
        long totalWords = 0;
        long totalParses = 0;
        long totalUnparsed = 0;
        long durationMs = 0;
    }

    private static WordAnalyses[] analyzeBatchWithFallback(List<String> batch,
                                                           IExternalMorphologicalAnalyzer wrapper,
                                                           MAService maService) {

        WordAnalyses[] analyses = null;

        try {
            analyses = wrapper.Analyze(batch);
        } catch (RuntimeException ex) {
            analyses = null;
        }

        if (analyses != null && analyses.length == batch.size()) {
            return analyses;
        }

        WordAnalyses[] fallback = new WordAnalyses[batch.size()];
        for (int i = 0; i < batch.size(); i++) {
            try {
                fallback[i] = maService.AnalyzeWord(batch.get(i), wrapper);
            } catch (RuntimeException ex) {
                fallback[i] = null;
            }
        }
        return fallback;
    }

    private static void processBatch(String datasetName,
                                     List<String> batch,
                                     ArrayList<IExternalMorphologicalAnalyzer> wrappers,
                                     Map<IExternalMorphologicalAnalyzer, WrapperStats> statsMap,
                                     BufferedWriter unparsedOut) throws IOException {

        MAService maService = new MAService();

        for (IExternalMorphologicalAnalyzer wrapper : wrappers) {
            String label = wrapperLabel(wrapper);
            WrapperStats stats = statsMap.get(wrapper);

            System.out.println("   -> " + datasetName + " | " + label + " | batch=" + batch.size());

            long t0 = System.currentTimeMillis();
            WordAnalyses[] analyses = analyzeBatchWithFallback(batch, wrapper, maService);
            long t1 = System.currentTimeMillis();

            stats.durationMs += (t1 - t0);

            for (int i = 0; i < batch.size(); i++) {
                String word = batch.get(i);
                WordAnalyses wa = analyses[i];

                stats.totalWords++;
                stats.totalParses += parseCount(wa);

                if (isUnparsed(wa)) {
                    stats.totalUnparsed++;
                    unparsedOut.write(datasetName);
                    unparsedOut.write("\t");
                    unparsedOut.write(label);
                    unparsedOut.write("\t");
                    unparsedOut.write(word);
                    unparsedOut.newLine();
                }
            }
        }
    }

    private static void processDataset(Path datasetPath,
                                       String datasetName,
                                       ArrayList<IExternalMorphologicalAnalyzer> wrappers,
                                       BufferedWriter unparsedOut,
                                       BufferedWriter summaryOut) throws IOException {

        if (!Files.exists(datasetPath)) {
            throw new IOException("Dataset bulunamadı: " + datasetPath.toAbsolutePath());
        }

        Map<IExternalMorphologicalAnalyzer, WrapperStats> statsMap = new LinkedHashMap<>();
        for (IExternalMorphologicalAnalyzer w : wrappers) {
            w.Init();
            statsMap.put(w, new WrapperStats());
        }

        List<String> batch = new ArrayList<>(BATCH_SIZE);
        long readLines = 0;
        boolean firstLine = true;

        try (BufferedReader br = Files.newBufferedReader(datasetPath, StandardCharsets.UTF_8)) {
            String line;

            while ((line = br.readLine()) != null) {
                String word = line.trim();
                if (word.isEmpty()) continue;

                if (firstLine) {
                    firstLine = false;
                    if (word.equalsIgnoreCase("token")) {
                        continue;
                    }
                }

                batch.add(word);
                readLines++;

                if (batch.size() >= BATCH_SIZE) {
                    System.out.println("==> " + datasetName + " batch start | readLines=" + readLines);
                    processBatch(datasetName, batch, wrappers, statsMap, unparsedOut);
                    unparsedOut.flush();
                    batch.clear();
                }
            }
        }

        if (!batch.isEmpty()) {
            System.out.println("==> " + datasetName + " last batch start | readLines=" + readLines);
            processBatch(datasetName, batch, wrappers, statsMap, unparsedOut);
            unparsedOut.flush();
            batch.clear();
        }

        for (IExternalMorphologicalAnalyzer wrapper : wrappers) {
            String label = wrapperLabel(wrapper);
            WrapperStats s = statsMap.get(wrapper);

            double sec = s.durationMs / 1000.0;

            summaryOut.write(datasetName);
            summaryOut.write("\t");
            summaryOut.write(label);
            summaryOut.write("\t");
            summaryOut.write(Long.toString(s.totalWords));
            summaryOut.write("\t");
            summaryOut.write(String.format(Locale.US, "%.3f", sec));
            summaryOut.write("\t");
            summaryOut.write(Long.toString(s.totalParses));
            summaryOut.write("\t");
            summaryOut.write(Long.toString(s.totalUnparsed));
            summaryOut.newLine();
            summaryOut.flush();

            System.out.println(
                    "SUMMARY | dataset=" + datasetName +
                            " | wrapper=" + label +
                            " | words=" + s.totalWords +
                            " | sec=" + sec +
                            " | parses=" + s.totalParses +
                            " | unparsed=" + s.totalUnparsed
            );
        }
    }

    public static void main(String[] args) throws IOException {

        ArrayList<IExternalMorphologicalAnalyzer> wrappers = generateWrappers();

        Path datasDir = Paths.get("Datas");
        Path outputsDir = datasDir.resolve("Outputs");
        Files.createDirectories(outputsDir);

        // Dosya adların farklıysa sadece burayı değiştir
        LinkedHashMap<String, Path> datasets = new LinkedHashMap<>();
        //datasets.put("lumees", datasDir.resolve("lumees_tokens_freq_ge_5.csv"));
        //datasets.put("cosmos", datasDir.resolve("cosmos_unique_tokens.csv"));
        datasets.put("umarigan", datasDir.resolve("umarigan_unique_tokens.csv"));

        Path summaryFile = outputsDir.resolve("corpus-summary.tsv");
        Path unparsedFile = outputsDir.resolve("corpus-unparsed.tsv");

        try (BufferedWriter summaryOut = Files.newBufferedWriter(
                summaryFile,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING);
             BufferedWriter unparsedOut = Files.newBufferedWriter(
                     unparsedFile,
                     StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.TRUNCATE_EXISTING)) {

            summaryOut.write("Dataset\tWrapper\tWords\tDurationSec\tParseCount\tUnparsedCount");
            summaryOut.newLine();

            unparsedOut.write("Dataset\tWrapper\tWord");
            unparsedOut.newLine();

            for (Map.Entry<String, Path> entry : datasets.entrySet()) {
                String datasetName = entry.getKey();
                Path datasetPath = entry.getValue();

                System.out.println("\n==============================");
                System.out.println("DATASET START: " + datasetName);
                System.out.println("==============================");

                processDataset(datasetPath, datasetName, wrappers, unparsedOut, summaryOut);

                System.out.println("DATASET END: " + datasetName);
            }
        }

        System.out.println("\nBitti.");
        System.out.println("Summary  -> " + summaryFile.toAbsolutePath());
        System.out.println("Unparsed -> " + unparsedFile.toAbsolutePath());
    }
}