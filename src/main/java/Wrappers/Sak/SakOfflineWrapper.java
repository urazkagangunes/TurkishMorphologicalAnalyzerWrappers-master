package Wrappers.Sak;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.AnalyzerOutputException;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import org.apache.commons.lang3.StringUtils;

import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Hashtable;
import java.util.List;
import java.util.regex.Pattern;

public class SakOfflineWrapper implements IExternalMorphologicalAnalyzer {
    private static final Pattern ENTRY = Pattern.compile(
            "\\('[^']+\\[[^']+\\]',\\s*[-+]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][-+]?\\d+)?\\)");

    String OfflineFilePath = null;
    Hashtable<String,String[]> OfflineParses;

    @Override
    public void Init() {

    }

    public SakOfflineWrapper(String offlineFilePath) {
        OfflineFilePath = offlineFilePath;
        if (StringUtils.isEmpty(OfflineFilePath)) throw new RuntimeException("offlineFilePath should be provided.");

        LoadOfflineParses();
    }

    protected void LoadOfflineParses(){
        OfflineParses = new Hashtable<>();

        try (BufferedReader reader = java.nio.file.Files.newBufferedReader(java.nio.file.Paths.get(OfflineFilePath))) {
            String word = null;
            ArrayList<String> results = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.trim().isEmpty()) {
                    if (word != null) store(word, results);
                    word = null;
                    results.clear();
                } else if (word == null) {
                    word = line.startsWith("\uFEFF") ? line.substring(1) : line;
                    if (word.isEmpty() || word.startsWith("('")) {
                        throw new AnalyzerOutputException(AnalyzerOutputException.Kind.MALFORMED_OUTPUT,
                                null, "Invalid Sak record header", line);
                    }
                } else {
                    if (!ENTRY.matcher(line).matches()) {
                        throw new AnalyzerOutputException(AnalyzerOutputException.Kind.MALFORMED_OUTPUT,
                                word, "Malformed offline Sak candidate", line);
                    }
                    results.add(line);
                }
            }
            if (word != null) store(word, results);
            if (OfflineParses.isEmpty()) throw new IOException("Empty Sak source");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void store(String word, List<String> results) {
        String[] block = results.toArray(new String[0]);
        String[] prior = OfflineParses.putIfAbsent(word, block);
        if (prior != null && !Arrays.equals(prior, block)) {
            throw new AnalyzerOutputException(AnalyzerOutputException.Kind.MISALIGNED_OUTPUT, word,
                    "Conflicting Sak records for the same spelling", null);
        }
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        WordAnalyses[] analyses = new WordAnalyses[words.size()];
        int i =0;
        for (String word : words) {
            String[] results = OfflineParses.get(word);
            if (results == null) {
                analyses[i++] = WordAnalyses.noResult(word, WordAnalyses.Status.SOURCE_MISSING, null);
                continue;
            }
            WordParse[] parses = new WordParse[results.length];
            for (int j = 0; j < results.length; j++) {
                parses[j] = new WordParse(results[j], new SakSegmenter().ExtractSegments(results[j])[0]);
            }
            analyses[i++] = new WordAnalyses(word, parses);
        }
        return analyses;
    }
}
