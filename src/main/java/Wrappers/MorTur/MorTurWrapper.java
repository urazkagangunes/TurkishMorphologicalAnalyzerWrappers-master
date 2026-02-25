package Wrappers.MorTur;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class MorTurWrapper implements IExternalMorphologicalAnalyzer {

    public String MorTurRootFolder;   // C:\Users\ASUS\Desktop\Tübitak\MorTur
    public String LauncherFileName;   // MorTurLauncher.bat

    // DEBUG
    public boolean KeepTempFiles = true;   // true iken input/output silinmez
    public int DebugPrintLines = 20;       // out dosyasından ilk N satırı konsola bas

    public MorTurWrapper(String morTurRootFolder, String launcherFileName) {
        MorTurRootFolder = morTurRootFolder;
        LauncherFileName = launcherFileName;
    }

    @Override
    public void Init() { }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        String runId = UUID.randomUUID().toString().replace("-", "");
        String inFileName = "mortur-in-" + runId + ".txt";
        String outFileName = "mortur-out-" + runId + ".txt";

        Path inFilePath = Paths.get(MorTurRootFolder, inFileName);
        Path outFilePath = Paths.get(MorTurRootFolder, outFileName);
        Path launcherPath = Paths.get(MorTurRootFolder, LauncherFileName);

        try {
            writeInputFileLF(words, inFilePath);   // LF ile yaz

            File launcher = launcherPath.toFile();
            if (!launcher.exists()) {
                throw new FileNotFoundException("Launcher not found: " + launcher.getAbsolutePath());
            }

            ProcessBuilder pb = new ProcessBuilder();
            pb.directory(new File(MorTurRootFolder));
            pb.redirectErrorStream(true);

            String absPath = launcher.getAbsolutePath();
            String name = launcher.getName().toLowerCase();

            if (name.endsWith(".bat") || name.endsWith(".cmd")) {
                pb.command("cmd.exe", "/c", absPath, inFileName, outFileName);
            } else {
                pb.command(absPath, inFileName, outFileName);
            }

            Process p = pb.start();

            // bat çoğu şeyi dosyaya redirect ediyor; yine de kalan output olabilir
            String logs = readFully(p.getInputStream());
            int exit = p.waitFor();

            if (exit != 0) {
                throw new IOException("MorTur launcher exit=" + exit + "\nLOGS:\n" + logs);
            }
            if (!Files.exists(outFilePath)) {
                throw new IOException("Output file not created: " + outFilePath + "\nLOGS:\n" + logs);
            }

            // DEBUG: path + ilk satırlar
            if (KeepTempFiles) {
                System.out.println("[MorTur DEBUG] IN  = " + inFilePath.toAbsolutePath());
                System.out.println("[MorTur DEBUG] OUT = " + outFilePath.toAbsolutePath());
                if (DebugPrintLines > 0) {
                    System.out.println("[MorTur DEBUG] OUT first lines:");
                    try (BufferedReader dbg = Files.newBufferedReader(outFilePath, StandardCharsets.UTF_8)) {
                        for (int i = 0; i < DebugPrintLines; i++) {
                            String l = dbg.readLine();
                            if (l == null) break;
                            System.out.println(l);
                        }
                    }
                }
            }

            // word -> analyses (order korunsun)
            Map<String, List<String>> map = new LinkedHashMap<>();
            for (String w : words) map.put(w, new ArrayList<>());

            // OUTPUT'u streaming oku
            try (BufferedReader br = Files.newBufferedReader(outFilePath, StandardCharsets.UTF_8)) {
                String line;
                while ((line = br.readLine()) != null) {
                    line = line.trim();
                    if (line.isEmpty()) continue;

                    Split s = splitLine(line);
                    if (s == null) continue;

                    // unknown => parse yok
                    if (s.unknown) continue;

                    map.computeIfAbsent(s.word, k -> new ArrayList<>()).add(s.analysis);
                }
            }

            MorTurSegmenter seg = new MorTurSegmenter();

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

            // cleanup
            if (!KeepTempFiles) {
                try { Files.deleteIfExists(inFilePath); } catch (IOException ignored) {}
                try { Files.deleteIfExists(outFilePath); } catch (IOException ignored) {}
            }

            return result;

        } catch (IOException | InterruptedException e) {
            throw new RuntimeException("MorTur çalıştırma hatası: " + e.getMessage(), e);
        }
    }

    // Windows'ta CRLF yerine LF yazalım
    private static void writeInputFileLF(List<String> words, Path filePath) throws IOException {
        Files.createDirectories(filePath.getParent());
        try (BufferedWriter w = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            for (int i = 0; i < words.size(); i++) {
                w.write(words.get(i));
                if (i + 1 != words.size()) w.write("\n"); // LF
            }
        }
    }

    /**
     * HFST/MorTur çıktısı:
     *  - Normal:   word \t analysis
     *  - Normal+:  word \t analysis \t weight
     *  - Unknown:  word \t word \t +?
     *
     * Burada 3. kolonu okuyup +? yakalıyoruz.
     */
    private static Split splitLine(String line) {
        String[] p = line.split("\t");
        if (p.length >= 2) {
            String w = p[0].trim();
            String analysis = p[1].trim();

            boolean unknown = false;

            // 3. kolon varsa (+? ya da weight)
            if (p.length >= 3) {
                String third = p[2].trim();
                if (third.contains("+?")) unknown = true;
            }

            // bazen +? analysis içinde de olabilir
            if (analysis.contains("+?")) unknown = true;

            // ek güvenlik: gerçek analizler genelde <...> içerir
            // (unknown satırında analysis kelimenin kendisi olur, < içermez)
            if (!analysis.contains("<")) unknown = true;

            if (w.isEmpty() || analysis.isEmpty()) return null;
            return new Split(w, analysis, unknown);
        }

        // space fallback (nadiren)
        int sp = line.indexOf(' ');
        if (sp > 0) {
            String w = line.substring(0, sp).trim();
            String analysis = line.substring(sp + 1).trim();
            boolean unknown = analysis.contains("+?") || !analysis.contains("<");
            if (w.isEmpty() || analysis.isEmpty()) return null;
            return new Split(w, analysis, unknown);
        }

        return null;
    }

    private static class Split {
        final String word;
        final String analysis;
        final boolean unknown;
        Split(String word, String analysis, boolean unknown) {
            this.word = word;
            this.analysis = analysis;
            this.unknown = unknown;
        }
    }

    private static String readFully(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
        return baos.toString(StandardCharsets.UTF_8.name());
    }
}