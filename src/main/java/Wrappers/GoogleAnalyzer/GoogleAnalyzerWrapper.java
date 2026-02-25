package Wrappers.GoogleAnalyzer;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class GoogleAnalyzerWrapper implements IExternalMorphologicalAnalyzer {

    public String GoogleAnalyzerRootFolder;  // C:\Users\ASUS\Desktop\Tübitak\GoogleAnalyzer
    public String LauncherFileName;          // GoogleLauncher.bat

    public GoogleAnalyzerWrapper(String rootFolder, String launcherFileName) {
        this.GoogleAnalyzerRootFolder = rootFolder;
        this.LauncherFileName = launcherFileName;
    }

    @Override
    public void Init() { }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        String runId = UUID.randomUUID().toString().replace("-", "");
        String inFileName = "gokhan-in-" + runId + ".txt";
        String outFileName = "gokhan-out-" + runId + ".txt";

        Path inFilePath = Paths.get(GoogleAnalyzerRootFolder, inFileName);
        Path outFilePath = Paths.get(GoogleAnalyzerRootFolder, outFileName);
        Path launcherPath = Paths.get(GoogleAnalyzerRootFolder, LauncherFileName);

        try {
            writeInputFileLF(words, inFilePath);

            File launcher = launcherPath.toFile();
            if (!launcher.exists()) {
                throw new FileNotFoundException("Launcher not found: " + launcher.getAbsolutePath());
            }

            ProcessBuilder pb = new ProcessBuilder();
            pb.directory(new File(GoogleAnalyzerRootFolder));
            pb.redirectErrorStream(true);

            String absPath = launcher.getAbsolutePath();
            pb.command("cmd.exe", "/c", absPath, inFileName, outFileName);

            long t0 = System.currentTimeMillis();
            Process p = pb.start();
            String logs = readFully(p.getInputStream());
            int exit = p.waitFor();
            long t1 = System.currentTimeMillis();

            System.out.println("      [GoogleWrapper] launcher ms=" + (t1 - t0) +
                    " | batchSize=" + words.size());

            if (exit != 0) {
                throw new IOException("GoogleLauncher exit=" + exit + "\nLOGS:\n" + logs);
            }

            if (!Files.exists(outFilePath)) {
                throw new IOException("Output file not created: " + outFilePath + "\nLOGS:\n" + logs);
            }

            // === PARSE MANTIĞIN AYNEN KORUNDU ===
            Map<String, List<String>> map = new LinkedHashMap<>();
            for (String w : words) map.put(w, new ArrayList<>());

            try (BufferedReader br = Files.newBufferedReader(outFilePath, StandardCharsets.UTF_8)) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;

                    int sp = line.indexOf(' ');
                    if (sp <= 0) continue;

                    String w = line.substring(0, sp).trim();
                    String analysis = line.substring(sp + 1).trim();
                    map.computeIfAbsent(w, k -> new ArrayList<>()).add(analysis);
                }
            }

            GoogleAnalyzerSegmenter seg = new GoogleAnalyzerSegmenter();

            WordAnalyses[] result = new WordAnalyses[words.size()];
            for (int i = 0; i < words.size(); i++) {
                String w = words.get(i);
                List<String> analyses = map.getOrDefault(w, Collections.emptyList());

                WordParse[] parses = new WordParse[analyses.size()];
                for (int j = 0; j < analyses.size(); j++) {
                    String expr = analyses.get(j);
                    WordParse parse = new WordParse(expr);
                    parse.Root = seg.ExtractRoot(expr);
                    parses[j] = parse;
                }

                WordAnalyses wa = new WordAnalyses(w, parses);
                wa.RawExpression = String.join("\n", analyses);
                result[i] = wa;
            }

            // cleanup (best-effort)
            try { Files.deleteIfExists(inFilePath); } catch (IOException ignored) {}
            try { Files.deleteIfExists(outFilePath); } catch (IOException ignored) {}

            return result;

        } catch (IOException | InterruptedException e) {
            throw new RuntimeException("GoogleAnalyzer çalıştırma hatası: " + e.getMessage(), e);
        }
    }

    private static void writeInputFileLF(List<String> words, Path filePath) throws IOException {
        Files.createDirectories(filePath.getParent());
        try (BufferedWriter w = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            for (int i = 0; i < words.size(); i++) {
                w.write(words.get(i));
                if (i + 1 != words.size()) w.write("\n");
            }
        }
    }

    private static String readFully(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
        return baos.toString(StandardCharsets.UTF_8);
    }
}