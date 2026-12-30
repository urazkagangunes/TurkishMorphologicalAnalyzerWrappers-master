package Wrappers.TRMorph;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.TransducerOutput;
import Wrappers.AnalyzerOutputException;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public class TRMorphWrapper implements IExternalMorphologicalAnalyzer {

    public String TRMorphRootFolder;        //"C:\\PROJECTS\\MLPractices\\Projects\\TRmorph"
    public String LauncherFileName;       //WinLauncher.bat

    public TRMorphWrapper(String trMorphRootFolder, String launcherFileName) {
        TRMorphRootFolder = trMorphRootFolder;
        LauncherFileName = launcherFileName;
    }

    @Override
    public void Init() {

    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        Path root = Paths.get(TRMorphRootFolder).toAbsolutePath();
        Path launcher = root.resolve(LauncherFileName);
        if (LauncherFileName.toLowerCase(Locale.ROOT).endsWith(".fst")) {
            return lookup(launcher, words);
        }
        Path input = root.resolve("gokhan-in.txt");
        Path output = root.resolve("gokhan-out.txt");
        // The installed WinLauncher uses fixed scratch names. Do not race a second writer.
        try (java.nio.channels.FileChannel guard = java.nio.channels.FileChannel.open(
                root.resolve(".trmorph.lock"), StandardOpenOption.CREATE, StandardOpenOption.WRITE);
             java.nio.channels.FileLock lock = guard.tryLock()) {
            if (lock == null) throw new IOException("TRMorph scratch directory is busy");
            if (!Files.isRegularFile(launcher)) throw new FileNotFoundException(launcher.toString());
            java.nio.file.attribute.FileTime before = Files.exists(output) ? Files.getLastModifiedTime(output) : null;
            Files.write(input, String.join("\n", words).getBytes(StandardCharsets.UTF_8));
            ProcessBuilder pb = new ProcessBuilder().directory(root.toFile()).redirectErrorStream(true);
            String name = launcher.getFileName().toString().toLowerCase(Locale.ROOT);
            if (name.endsWith(".bat") || name.endsWith(".cmd")) {
                pb.command("cmd.exe", "/c", launcher.toString());
            } else if (name.endsWith(".sh") && File.separatorChar == '\\') {
                pb.command("wsl.exe", "--exec", "bash", launcher.getFileName().toString());
            } else pb.command(launcher.toString());

            Process process = pb.start();
            byte[] logs;
            try (InputStream in = process.getInputStream()) { logs = in.readAllBytes(); }
            int exit = process.waitFor();
            if (exit != 0) throw new IOException("TRMorph launcher exit=" + exit + " " + new String(logs, StandardCharsets.UTF_8));
            if (!Files.isRegularFile(output) || Files.getLastModifiedTime(output).equals(before)) {
                throw new AnalyzerOutputException(AnalyzerOutputException.Kind.MISSING_OUTPUT, null,
                        "TRMorph did not produce a fresh output file", null);
            }
            return parse(output, words);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new RuntimeException("TRMorph: " + e.getMessage(), e);
        }
    }

    /** Run the same flookup command with private files, leaving the legacy scratch pair untouched. */
    private static WordAnalyses[] lookup(Path fst, List<String> words) {
        Path input = null, output = null;
        try {
            if (!Files.isRegularFile(fst)) throw new FileNotFoundException(fst.toString());
            input = Files.createTempFile("trmorph-in-", ".txt");
            output = Files.createTempFile("trmorph-out-", ".txt");
            Files.write(input, (String.join("\n", words) + "\n").getBytes(StandardCharsets.UTF_8));
            ProcessBuilder pb = new ProcessBuilder().directory(fst.getParent().toFile());
            String file = "./" + fst.getFileName();
            if (File.separatorChar == '\\') pb.command("wsl.exe", "-d", "Ubuntu", "--exec", "flookup", file);
            else pb.command("flookup", file);
            Process process = pb.redirectInput(input.toFile()).redirectOutput(output.toFile()).start();
            byte[] logs;
            try (InputStream in = process.getErrorStream()) { logs = in.readAllBytes(); }
            int exit = process.waitFor();
            if (exit != 0) throw new IOException("flookup exit=" + exit + " " + new String(logs, StandardCharsets.UTF_8));
            return parse(output, words);
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new RuntimeException("TRMorph: " + e.getMessage(), e);
        } finally {
            for (Path path : new Path[]{input, output}) {
                if (path != null) try { Files.deleteIfExists(path); } catch (IOException ignored) { }
            }
        }
    }

    private static WordAnalyses[] parse(Path output, List<String> words) throws IOException {
        TRMorphSegmenter segmenter = new TRMorphSegmenter();
        try (BufferedReader reader = Files.newBufferedReader(output)) {
            return TransducerOutput.read(reader, words, false, expr -> segmenter.ExtractSegments(expr)[0]);
        }
    }
}
