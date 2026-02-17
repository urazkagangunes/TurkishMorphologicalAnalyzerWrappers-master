package Wrappers.TRMorph;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;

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

    public WordAnalyses[] Analyze(List<String> words) {
        String inFileName = "gokhan-in.txt";
        Path inFilePath = Paths.get(TRMorphRootFolder, inFileName);
        String outFileName = "gokhan-out.txt";
        Path outFilePath = Paths.get(TRMorphRootFolder, outFileName);
        WriteInputFile(words, inFilePath.toString());
        Path launcherPath = Paths.get(TRMorphRootFolder, LauncherFileName);
        try {
            File launcher = launcherPath.toFile();
            if (!launcher.exists()) {
                throw new FileNotFoundException("Launcher not found: " + launcher.getAbsolutePath());
            }
            if (!launcher.canExecute()) {
                launcher.setExecutable(true);
            }

            //ProcessBuilder pb = new ProcessBuilder();
            //if (launcher.getName().endsWith(".sh")) {
            //    pb.command("/bin/bash", launcher.getName());
            //} else {
            //    pb.command(launcher.getName());
            //}
            //String launcherName = launcher.getName().toLowerCase();

            //Windows wsl ubuntu üzerinden çalıştırmak için
            ProcessBuilder pb = new ProcessBuilder();
            pb.directory(new File(this.TRMorphRootFolder));
            pb.redirectErrorStream(true);

            String name = launcher.getName().toLowerCase();
            String absPath = launcher.getAbsolutePath();

            if (name.endsWith(".bat") || name.endsWith(".cmd")) {
                // Windows: .bat/.cmd çalıştırmak için cmd.exe şart
                pb.command("cmd.exe", "/c", absPath);
            } else if (name.endsWith(".sh")) {
                // WSL bash ile çalıştıracaksan (gerekirse)
                pb.command("wsl", "bash", absPath);
            } else {
                pb.command(absPath);
            }

            Process p = pb.start();
            int exitCode = p.waitFor();
            if (exitCode != 0) {
                throw new IOException("TRmorph launcher exited with code " + exitCode + " (" + launcher.getName() + ")");
            }

            String output = ReadOutputFile(outFilePath);
            String[] strs = output.split("\n\n");
            int wordCount = strs.length;
            WordAnalyses[] wordAnalyses = new WordAnalyses[wordCount];
            for (int i = 0; i < wordCount; i++) {
                String rawLines = strs[i];
                String[] lines = rawLines.split("\n");
                int wordAnalysisCount = lines.length;
                WordAnalyses word = new WordAnalyses(words.get(i));
                word.RawExpression = rawLines;
                ArrayList<WordParse> parses = new ArrayList<>();
                for (int j = 0; j < wordAnalysisCount; j++) {
                    if (lines[j].trim().isEmpty()) continue;
                    String[] pair = lines[j].split("\t");
                    if (pair.length < 2) continue;
                    String expr = pair[1];
                    if (expr.equals("+?")) continue;
                    WordParse parse = new WordParse(expr);
                    parse.Root = new TRMorphSegmenter().ExtractSegments(expr)[0];
                    parses.add(parse);
                }
                word.Parses = parses.toArray(new WordParse[0]);
                wordAnalyses[i] = word;
            }
            return wordAnalyses;

        } catch (IOException | InterruptedException e) {
            throw new RuntimeException("TRMorph çalıştırma hatası: " + e.getMessage(), e);
        }
    }

    private String ReadOutputFile(Path outFilePath) throws IOException {        //TODO: randomize filenames.
        byte[] bytes = Files.readAllBytes(outFilePath);
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private void WriteInputFile(List<String> words, String fileName){
        BufferedWriter writer = null;
        try {
            writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(fileName), StandardCharsets.UTF_8));
            for (int i = 0; i < words.size(); i++) {
                writer.write(words.get(i));
                if (i+1 != words.size()) writer.write("\n");        //if not the last line
            }
        } catch (IOException e) {
            e.printStackTrace();
        } finally{
            if(writer != null) try {
                writer.close();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }
}
