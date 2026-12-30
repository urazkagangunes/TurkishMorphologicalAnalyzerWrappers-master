package Wrappers.Sak;

import Wrappers.AnalyzerOutputException;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;

import static Wrappers.AnalyzerOutputException.Kind.*;

/** One network-isolated MP-1.0-Linux64 worker per run. The offline archive uses a separate alias. */
public final class SakMPWrapper implements IExternalMorphologicalAnalyzer {
    public static final Path WORKER = Paths.get("scripts", "sakmp_worker.py");
    private static final Gson JSON = new Gson();
    private static final Pattern WEIGHT = Pattern.compile(", [-+]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][-+]?\\d+)?\\)$");
    private final Process process;
    private final BufferedWriter input;
    private final BufferedReader output;
    private final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "SakMP-stdio");
        thread.setDaemon(true);
        return thread;
    });

    public SakMPWrapper(Path fst, JsonObject meta) throws IOException {
        Path root = Paths.get("").toAbsolutePath().normalize();
        Path model = fst.toAbsolutePath().normalize();
        if (!model.startsWith(root) || !Files.isRegularFile(model) || !Files.isRegularFile(WORKER)) {
            throw new IOException("SakMP expects a local FST under the project root and " + WORKER);
        }
        boolean windows = File.separatorChar == '\\';
        String base = (windows ? "/home/ubuntu_user" : System.getProperty("user.home")) + "/.local/share/sakmp-1.0";
        List<String> command = new ArrayList<>();
        if (windows) command.addAll(List.of("wsl.exe", "-d", "Ubuntu", "-u", "ubuntu_user", "--exec"));
        command.addAll(List.of("unshare", "--user", "--map-current-user", "--net", "--", "env", "-i",
                "LANG=en_US.UTF-8", "LOCPATH=" + base + "/locale", base + "/python/bin/python2.7",
                "-E", "-B", "-S", "-u", WORKER.toString().replace('\\', '/'),
                root.relativize(model).toString().replace('\\', '/')));
        process = new ProcessBuilder(command).directory(root.toFile()).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        input = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
        output = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
        try {
            JsonObject hello = strict(exchange(null)).getAsJsonObject();
            if (!"sakmp-1".equals(hello.get("protocol").getAsString())
                    || !"en_US.UTF-8".equals(hello.get("locale").getAsString())
                    || !"2.7.18".equals(hello.get("python").getAsString())) {
                throw new IOException("Unexpected SakMP runtime or locale");
            }
            for (String field : List.of("worker_sha256", "artifact_sha256", "resource_sha256")) {
                if (!meta.get(field).equals(hello.get(field))) throw new IOException("Mismatched SakMP " + field);
            }
            meta.add("sakmp", hello);
        } catch (IOException | RuntimeException bad) {
            close();
            throw new IOException("SakMP startup failed. Check the private Python runtime, locale and model files.", bad);
        }
    }

    @Override public void Init() { }

    private String exchange(String request) {
        Future<String> reply = io.submit(() -> {
            if (request != null) {
                input.write(request);
                input.write('\n');
                input.flush();
            }
            return output.readLine();
        });
        try {
            String line = reply.get(120, TimeUnit.SECONDS);
            if (line == null) throw new AnalyzerOutputException(MISSING_OUTPUT, null, "SakMP worker stopped", null);
            return line;
        } catch (InterruptedException | ExecutionException | TimeoutException failure) {
            process.destroyForcibly();
            if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("SakMP communication failed: " + failure, failure);
        }
    }

    @Override public synchronized WordAnalyses[] Analyze(List<String> words) {
        return decode(exchange(JSON.toJson(words)), words);
    }

    private static JsonElement strict(String line) throws IOException {
        try (JsonReader reader = new JsonReader(new StringReader(line))) {
            reader.setStrictness(Strictness.STRICT);
            JsonElement element = JsonParser.parseReader(reader);
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IOException("Trailing JSON data");
            return element;
        }
    }

    private static String string(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Expected a string");
        }
        return value.getAsString();
    }

    static WordAnalyses[] decode(String line, List<String> words) {
        String word = null;
        JsonElement evidence = null;
        try {
            JsonArray rows = strict(line).getAsJsonArray();
            if (rows.size() != words.size()) {
                throw new AnalyzerOutputException(rows.size() < words.size() ? MISSING_OUTPUT : MISALIGNED_OUTPUT,
                        null, "Wrong SakMP batch length", line);
            }
            WordAnalyses[] batch = new WordAnalyses[words.size()];
            for (int i = 0; i < words.size(); i++) {
                word = words.get(i);
                evidence = rows.get(i);
                JsonArray row = evidence.getAsJsonArray();
                if (row.size() != 2 || !word.equals(string(row.get(0)))) {
                    throw new AnalyzerOutputException(MISALIGNED_OUTPUT, word, "Unexpected SakMP token", row.toString());
                }
                JsonArray candidates = row.get(1).getAsJsonArray();
                WordParse[] parses = new WordParse[candidates.size()];
                StringBuilder raw = new StringBuilder(word).append('\n');
                for (int j = 0; j < parses.length; j++) {
                    JsonArray pair = candidates.get(j).getAsJsonArray();
                    if (pair.size() != 2) throw new IllegalArgumentException("Invalid SakMP pair");
                    String tuple = string(pair.get(0)), stem = string(pair.get(1));
                    int comma = tuple.lastIndexOf(", ");
                    if (stem.trim().isEmpty() || comma < 7 || !(tuple.startsWith("('") || tuple.startsWith("(\""))
                            || tuple.charAt(comma - 1) != tuple.charAt(1) || tuple.charAt(comma - 2) != ']'
                            || tuple.indexOf('[') < 3 || tuple.indexOf(']') <= tuple.indexOf('[') + 1
                            || tuple.contains("\n") || tuple.contains("\r")
                            || !WEIGHT.matcher(tuple).find()) {
                        throw new IllegalArgumentException("Invalid SakMP tuple or stem");
                    }
                    parses[j] = new WordParse(tuple, stem);
                    raw.append(tuple).append('\n');
                }
                batch[i] = new WordAnalyses(word, parses);
                batch[i].RawExpression = raw.append('\n').toString();
            }
            return batch;
        } catch (IOException | JsonParseException | IllegalStateException | IllegalArgumentException e) {
            throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Invalid SakMP response",
                    evidence == null ? line : evidence.toString());
        }
    }

    @Override public void close() {
        io.shutdownNow();
        try {
            input.close();
            if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly();
        } catch (IOException | InterruptedException e) {
            process.destroyForcibly();
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
        } finally {
            try { output.close(); } catch (IOException ignored) { }
        }
    }
}
