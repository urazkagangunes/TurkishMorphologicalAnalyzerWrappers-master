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

        File file = new File(OfflineFilePath);
        BufferedReader br = null;
        try {
            try {
                br = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
            } catch (UnsupportedEncodingException e) {
                e.printStackTrace();
            }
        } catch (FileNotFoundException e) {
            e.printStackTrace();
        }

        String st;
        try {
            boolean newWord = true;
            ArrayList<String> results = new ArrayList<>();
            String word = null;
            while ((st = br.readLine()) != null) {
                if (StringUtils.isEmpty(st)) {
                    OfflineParses.put(word,results.toArray(new String[results.size()]));
                    newWord = true;
                    results = new ArrayList<>();
                    continue;
                }
                if (newWord) {
                    word = st;
                    newWord = false;
                } else {
                    results.add(st);
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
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
                    parses[parseIndex] = parse;
                }
            }
            WordAnalyses analyze = new WordAnalyses(word,parses);
            analyses[i] = analyze;
            i++;
        }
        return analyses;
    }
}
