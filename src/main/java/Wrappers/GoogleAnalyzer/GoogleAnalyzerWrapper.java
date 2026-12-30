package Wrappers.GoogleAnalyzer;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import Wrappers.AnalyzerOutputException;
import com.google.gson.*;
import com.google.gson.stream.JsonReader;

import static Wrappers.AnalyzerOutputException.Kind.*;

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

    public boolean usesLegacyOutput() {
        return !LauncherFileName.toLowerCase(Locale.ROOT).endsWith(".py");
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        Path folder = Paths.get(GoogleAnalyzerRootFolder).toAbsolutePath();
        Path launcher = folder.resolve(LauncherFileName);
        boolean checked = !usesLegacyOutput();
        String id = UUID.randomUUID().toString().replace("-", "");
        Path input = folder.resolve("gokhan-in-" + id + ".txt");
        Path output = folder.resolve("gokhan-out-" + id + ".txt");
        try {
            if (!Files.isRegularFile(launcher)) throw new FileNotFoundException(launcher.toString());
            Files.write(input, String.join("\n", words).getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE_NEW);
            ProcessBuilder pb = new ProcessBuilder().directory(folder.toFile());
            if (checked) {
                if (File.separatorChar == '\\') {
                    pb.command("wsl.exe", "-d", "Ubuntu", "-u", "ubuntu_user", "--exec",
                            "/home/ubuntu_user/.pyenv/versions/3.9.19/bin/python", "-I", "-B", "-X", "utf8",
                            launcher.getFileName().toString());
                } else pb.command("python3", "-B", "-X", "utf8", launcher.toString());
                pb.redirectInput(input.toFile()).redirectOutput(output.toFile());
            } else {
                pb.command("cmd.exe", "/c", launcher.toString(), input.getFileName().toString(), output.getFileName().toString());
                pb.redirectErrorStream(true);
            }
            Process process = pb.start();
            byte[] logs;
            try (InputStream in = checked ? process.getErrorStream() : process.getInputStream()) {
                logs = in.readAllBytes();
            }
            int exit = process.waitFor();
            if (exit != 0) throw new IOException("Google launcher exit=" + exit + " " + new String(logs, StandardCharsets.UTF_8));
            if (!Files.isRegularFile(output)) {
                throw new AnalyzerOutputException(MISSING_OUTPUT, null, "No Google output file", null);
            }
            try (BufferedReader reader = Files.newBufferedReader(output)) {
                return checked ? readChecked(reader, words) : readLegacy(reader, words);
            }
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new RuntimeException("GoogleAnalyzer: " + e.getMessage(), e);
        } finally {
            for (Path path : List.of(input, output)) {
                try { Files.deleteIfExists(path); } catch (IOException ignored) { }
            }
        }
    }

    private static WordParse candidate(String word, String expr) {
        int start = expr.indexOf('[');
        if (start < 1 || expr.indexOf(']', start) <= start + 1 || expr.contains("+?")
                || (!expr.endsWith("]") && !expr.endsWith(")"))) {
            throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Invalid Google analysis", expr);
        }
        boolean inTag = false;
        for (int i = start; i < expr.length(); i++) {
            char ch = expr.charAt(i);
            if (ch != '[' && ch != ']') continue;
            if (inTag == (ch == '[') || (ch == ']' && expr.charAt(i - 1) == '[')) {
                throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Invalid Google tag", expr);
            }
            inTag = ch == '[';
        }
        if (inTag) throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Unclosed Google tag", expr);
        String root = new GoogleAnalyzerSegmenter().ExtractRoot(expr);
        if (root == null || root.isEmpty()) {
            throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Missing Google root", expr);
        }
        return new WordParse(expr, root);
    }

    /** The checked launcher preserves occurrence order and always emits an array, even for zero analyses. */
    static WordAnalyses[] readChecked(BufferedReader reader, List<String> words) throws IOException {
        WordAnalyses[] results = new WordAnalyses[words.size()];
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            String line = reader.readLine();
            if (line == null) throw new AnalyzerOutputException(MISSING_OUTPUT, word, "Missing Google row", null);
            try (JsonReader json = new JsonReader(new StringReader(line))) {
                json.setStrictness(Strictness.STRICT);
                json.beginArray();
                if (json.peek() != com.google.gson.stream.JsonToken.STRING || !word.equals(json.nextString())) {
                    throw new AnalyzerOutputException(MISALIGNED_OUTPUT, word, "Unexpected Google token", line);
                }
                json.beginArray();
                List<WordParse> parses = new ArrayList<>();
                while (json.hasNext()) {
                    if (json.peek() != com.google.gson.stream.JsonToken.STRING) throw new IOException("Expected expression");
                    parses.add(candidate(word, json.nextString()));
                }
                json.endArray();
                json.endArray();
                if (json.peek() != com.google.gson.stream.JsonToken.END_DOCUMENT) throw new IOException("Extra data");
                results[i] = new WordAnalyses(word, parses.toArray(new WordParse[0]));
                results[i].RawExpression = line;
            } catch (IOException | IllegalStateException e) {
                throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Invalid Google record", line);
            }
        }
        String extra = reader.readLine();
        if (extra != null) throw new AnalyzerOutputException(MISALIGNED_OUTPUT, null, "Extra Google row", extra);
        return results;
    }

    // The old unordered CLI omits zero-candidate inputs. Absence cannot prove a successful query.
    static WordAnalyses[] readLegacy(BufferedReader reader, List<String> words) throws IOException {
        Map<String, List<WordParse>> map = new LinkedHashMap<>();
        for (String word : words) {
            if (map.put(word, new ArrayList<>()) != null) {
                throw new AnalyzerOutputException(MISALIGNED_OUTPUT, word, "Repeated key in legacy Google batch", null);
            }
        }
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.trim().isEmpty()) continue;
            int split = line.indexOf(' ');
            if (split <= 0) throw new AnalyzerOutputException(MALFORMED_OUTPUT, null, "Invalid Google row", line);
            String word = line.substring(0, split);
            if (!map.containsKey(word)) throw new AnalyzerOutputException(MISALIGNED_OUTPUT, word, "Extra Google key", line);
            map.get(word).add(candidate(word, line.substring(split + 1).trim()));
        }
        WordAnalyses[] results = new WordAnalyses[words.size()];
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            List<WordParse> parses = map.get(word);
            if (parses.isEmpty()) throw new AnalyzerOutputException(MISSING_OUTPUT, word,
                    "Legacy Google output is ambiguous. Use scripts/google_morph_checked.py", null);
            results[i] = new WordAnalyses(word, parses.toArray(new WordParse[0]));
        }
        return results;
    }
}
