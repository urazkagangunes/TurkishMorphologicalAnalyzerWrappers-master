package Batch;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import org.apache.commons.lang3.time.DurationFormatUtils;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Locale;

public class BatchMA {

    public ILogger Logger = new NullLogger();

    public int LineBatchSize = 100000;

    public BatchMA(int lineBatchSize) {
        LineBatchSize = lineBatchSize;
    }

    public BatchMA() {
    }

    public void Analyze(String corpusName, IExternalMorphologicalAnalyzer ma) throws Exception {
        String corpusPath = Resources.GetCorpusPath(corpusName);
        File file = new File(corpusPath);
        System.out.println("Loading corpus: " + corpusPath);
        System.out.println("Batch size:    " + nf(LineBatchSize) + " lines");
        System.out.println();

        ArrayList<String> words = new ArrayList<>();
        ArrayList<Duration> durations = new ArrayList<>();
        int iter = 1;
        int s = 1;
        int totalWords = 0;
        int analysisTotal = 0;
        int parsesTotal = 0;
        int progressEvery = Math.max(1, LineBatchSize / 10);

        try (BufferedReader reader = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                String[] tokens = line.split(" ");
                for (String token : tokens) {
                    words.add(token);
                }

                if (s % progressEvery == 0) {
                    int percent = (int) (((s - 1L) % LineBatchSize + 1) * 100 / LineBatchSize);
                    Logger.Log(String.format("  [Batch %d] %3d%%  (%s lines, %s words buffered)",
                            iter, percent, nf(s), nf(words.size())));
                }

                if (s / iter / LineBatchSize == 1) {
                    Path outFilePath = Paths.get("C:\\TEMP", corpusName, iter + ".analyze");
                    Files.createDirectories(outFilePath.getParent());
                    try (BufferedWriter bWriter = Files.newBufferedWriter(outFilePath, StandardCharsets.UTF_8)) {
                        int batchWords = words.size();
                        totalWords += batchWords;
                        Instant iterBegin = Instant.now();
                        WordAnalyses[] analyses = ma.Analyze(words);
                        analysisTotal += analyses.length;
                        int batchParses = 0;
                        for (WordAnalyses analyse : analyses) {
                            batchParses += analyse.Parses.length;
                            for (WordParse parse : analyse.Parses) {
                                bWriter.write(parse.Expression);
                            }
                        }
                        parsesTotal += batchParses;
                        Instant iterEnd = Instant.now();
                        Duration iterDuration = Duration.between(iterBegin, iterEnd);
                        durations.add(iterDuration);
                        logBatchDone(iter, false, batchWords, analyses.length, batchParses, iterDuration, outFilePath);
                    }
                    words = new ArrayList<>();
                    iter++;
                }
                s++;
            }
        }

        // Final partial batch
        if (words.size() > 0) {
            int batchWords = words.size();
            totalWords += batchWords;
            Instant iterBegin = Instant.now();
            WordAnalyses[] analyses = ma.Analyze(words);
            analysisTotal += analyses.length;
            int batchParses = 0;
            for (WordAnalyses analyse : analyses) {
                batchParses += analyse.Parses.length;
            }
            parsesTotal += batchParses;
            Instant iterEnd = Instant.now();
            Duration iterDuration = Duration.between(iterBegin, iterEnd);
            durations.add(iterDuration);
            logBatchDone(iter, true, batchWords, analyses.length, batchParses, iterDuration, null);
        }

        // Run summary
        Logger.Log("");
        Logger.Log("================================================================");
        Logger.Log(" Run summary");
        Logger.Log("================================================================");
        StringBuilder perBatch = new StringBuilder();
        for (int i = 0; i < durations.size(); i++) {
            if (i > 0) perBatch.append(", ");
            perBatch.append(DurationFormatUtils.formatDuration(durations.get(i).toMillis(), "HH:mm:ss"));
        }
        int fullBatches = durations.size() - (words.size() > 0 ? 0 : 0); // size already includes partial if any
        Logger.Log(String.format("  Batches:  %d", durations.size()));
        Logger.Log(String.format("  Words:    %s", nf(totalWords)));
        Logger.Log(String.format("  Analyses: %s", nf(analysisTotal)));
        Logger.Log(String.format("  Parses:   %s", nf(parsesTotal)));
        Logger.Log("  Per-batch elapsed: " + perBatch);
    }

    private void logBatchDone(int iter, boolean partial, int batchWords, int analyses, int parses,
                              Duration elapsed, Path outFile) {
        long ms = elapsed.toMillis();
        long throughput = ms > 0 ? (long) batchWords * 1000L / ms : batchWords;
        String tag = partial ? "Final partial batch " + iter : "Batch " + iter;
        Logger.Log("");
        Logger.Log("  +-- " + tag + " done --");
        Logger.Log(String.format("  | elapsed:   %s", DurationFormatUtils.formatDuration(ms, "HH:mm:ss")));
        Logger.Log(String.format("  | words:     %s  (%s words/sec)", nf(batchWords), nf(throughput)));
        Logger.Log(String.format("  | analyses:  %s", nf(analyses)));
        Logger.Log(String.format("  | parses:    %s", nf(parses)));
        if (outFile != null) {
            Logger.Log("  | output:    " + outFile);
        }
        Logger.Log("");
    }

    private static String nf(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    public void WriteIterationToFile(int iter, String corpusName) throws IOException {
        Path outFilePath = Paths.get("C:\\TEMP", corpusName, iter + ".analyze");
        Files.createDirectories(outFilePath.getParent());
        try (BufferedWriter bWriter = Files.newBufferedWriter(outFilePath, StandardCharsets.UTF_8)) {
            //bWriter.write();
            Logger.Log("Done writing file: " + outFilePath);
        }
    }
}