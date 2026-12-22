package Wrappers.Sak;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import org.apache.commons.lang3.StringUtils;

import java.io.*;
import java.util.ArrayList;
import java.util.Hashtable;
import java.util.List;

public class SakOfflineWrapper implements IExternalMorphologicalAnalyzer {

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
                if (line.isEmpty()) {
                    if (word != null) OfflineParses.put(word, results.toArray(new String[0]));
                    word = null;
                    results.clear();
                } else if (word == null) {
                    word = line;
                } else {
                    results.add(line);
                }
            }
            if (word != null) OfflineParses.put(word, results.toArray(new String[0]));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        WordAnalyses[] analyses = new WordAnalyses[words.size()];
        int i =0;
        for (String word : words) {
            String[] results = OfflineParses.get(word);
            WordParse[] parses = new WordParse[0];
            if(results != null) {
                parses = new WordParse[results.length];
                int parseIndex = 0;
                for (String result : results) {
                    WordParse parse = new WordParse(result);
                    parse.Root = new SakSegmenter().ExtractSegments(result)[0];
                    parses[parseIndex++] = parse;
                }
            }
            WordAnalyses analyze = new WordAnalyses(word,parses);
            analyses[i] = analyze;
            i++;
        }
        return analyses;
    }
}
