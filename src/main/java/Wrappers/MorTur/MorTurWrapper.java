package Wrappers.MorTur;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.AnalyzerOutputException;
import Wrappers.WordAnalyses;
import Wrappers.TransducerOutput;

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
            if (!Files.isRegularFile(outFilePath)) {
                throw new AnalyzerOutputException(AnalyzerOutputException.Kind.MISSING_OUTPUT,
                        null, "No MorTur output file", logs);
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

            WordAnalyses[] result;
            try (BufferedReader br = Files.newBufferedReader(outFilePath, StandardCharsets.UTF_8)) {
                result = TransducerOutput.read(br, words, true, new MorTurSegmenter()::ExtractRoot);
            }

            return result;

        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new RuntimeException("MorTur çalıştırma hatası: " + e.getMessage(), e);
        } finally {
            if (!KeepTempFiles) {
                try { Files.deleteIfExists(inFilePath); } catch (IOException ignored) {}
                try { Files.deleteIfExists(outFilePath); } catch (IOException ignored) {}
            }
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

    private static String readFully(InputStream is) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) baos.write(buf, 0, n);
        return baos.toString(StandardCharsets.UTF_8.name());
    }
}
