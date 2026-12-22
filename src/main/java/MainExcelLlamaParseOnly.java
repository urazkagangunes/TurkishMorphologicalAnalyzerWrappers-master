import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Tests.BenchmarkReport;
import Tests.BenchmarkScore;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Prediction;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Status;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;

/** One model and condition per benchmark run. Never start a benchmark on a default IDE launch. */
public class MainExcelLlamaParseOnly {
    private static final Path BENCHMARK = Paths.get("Resources/Tests/cases3.xlsx");
    private static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    private static final Map<String, String> MODELS = Map.of(
            "llama", "llama3.1:8b", "qwen", "qwen3:4b-instruct", "aya", "aya-expanse:8b");

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println("--prompts FILE | --smoke DIR | --run llama|qwen|aya CONDITION DIR | --score DIR FILE");
            System.out.println("Conditions: " + Arrays.toString(MorphologyPrompt.values()));
        } else if (args.length == 3 && args[0].equals("--score")) {
            score(Paths.get(args[1]), Paths.get(args[2]), benchmarkInputs());
        } else if (args.length == 2 && args[0].equals("--prompts")) {
            JsonObject prompts = new JsonObject();
            prompts.addProperty("system", MorphologyPrompt.SYSTEM);
            for (MorphologyPrompt p : MorphologyPrompt.values()) prompts.addProperty(p.name(), p.user("{{TOKEN}}"));
            save(Paths.get(args[1]), prompts);
        } else if (args.length == 2 && args[0].equals("--smoke")) {
            Path out = newDirectory(args[1]);
            boolean ok = true;
            for (String model : List.of("llama", "qwen", "aya")) {
                ok &= run(model, MorphologyPrompt.FEW_A, Files.createDirectory(out.resolve(model)), null);
            }
            if (!ok) throw new IOException("Inspect smoke predictions before any benchmark.");
        } else if (args.length == 4 && args[0].equals("--run") && MODELS.containsKey(args[1])) {
            MorphologyPrompt condition = MorphologyPrompt.valueOf(args[2]);
            List<Input> inputs = benchmarkInputs();
            Path dir = newDirectory(args[3]);
            run(args[1], condition, dir, inputs);
            score(dir, dir.resolve("metrics.tsv"), inputs);
        } else {
            throw new IllegalArgumentException("Unknown arguments. Run without arguments for usage.");
        }
    }

    private static List<Input> benchmarkInputs() throws IOException {
        List<Input> inputs = new LlamaParseOnlyRunner(BENCHMARK.toString()).loadInputs();
        if (inputs.size() != 28900) throw new IOException("Unexpected cases3 size: " + inputs.size());
        return inputs;
    }

    private static String benchmarkHash() throws Exception {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(BENCHMARK));
        StringBuilder hex = new StringBuilder();
        for (byte b : hash) hex.append(String.format(Locale.ROOT, "%02x", b));
        return hex.toString();
    }

    // Replay the saved responses without contacting Ollama or trusting cached root fields.
    static void score(Path dir, Path output, List<Input> inputs) throws Exception {
        JsonObject meta;
        try (BufferedReader reader = Files.newBufferedReader(dir.resolve("manifest.json"))) {
            meta = JsonParser.parseReader(reader).getAsJsonObject();
        }
        if (!"benchmark".equals(meta.get("mode").getAsString())
                || meta.get("expected").getAsInt() != inputs.size()
                || !benchmarkHash().equals(meta.get("sha256").getAsString())) {
            throw new IOException("Manifest does not match the benchmark");
        }
        JsonObject request = meta.getAsJsonObject("requestTemplate");
        String model = request.get("model").getAsString();
        MorphologyPrompt condition = MorphologyPrompt.valueOf(meta.get("condition").getAsString());
        LlamaTurkishWrapper client = new LlamaTurkishWrapper(model, condition);
        if (!MODELS.containsValue(model) || !client.request("{{TOKEN}}").equals(request)) {
            throw new IOException("Unexpected model or prompt settings");
        }
        BenchmarkReport report = new BenchmarkReport();
        Map<String, Input> remaining = new HashMap<>();
        for (Input input : inputs) remaining.put(input.id, input);
        try (BufferedReader reader = Files.newBufferedReader(dir.resolve("predictions.jsonl"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                JsonObject row = JsonParser.parseString(line).getAsJsonObject();
                String id = row.get("id").getAsString();
                Input input = remaining.remove(id);
                if (input == null || !input.token.equals(row.get("token").getAsString())) {
                    throw new IOException("Unknown, duplicate or mismatched input: " + id);
                }
                JsonObject saved = row.getAsJsonObject("prediction");
                if (!saved.has("raw")) throw new IOException("Missing response at " + id);
                Prediction result = LlamaTurkishWrapper.decode(saved.get("raw").getAsString());
                if (result.status == Status.API_ERROR || result.status == Status.TRANSPORT_ERROR
                        || !JSON.toJsonTree(result).equals(saved)) {
                    throw new IOException("Failed or inconsistent prediction at " + id);
                }
                report.add(input.CategoryID, BenchmarkScore.evaluate(input, result.asAnalysis(input.token)));
            }
        }
        if (!remaining.isEmpty()) throw new IOException("Missing predictions: " + remaining.size());
        report.writeTsv(client.systemName(), output);
    }

    private static Path newDirectory(String name) throws IOException {
        Path dir = Paths.get(name);
        if (dir.getParent() != null) Files.createDirectories(dir.getParent());
        return Files.createDirectory(dir);
    }

    private static void save(Path file, JsonObject value) throws IOException {
        Files.write(file, (PRETTY.toJson(value) + "\n").getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE_NEW);
    }

    private static String git(String... args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("git"));
        cmd.addAll(Arrays.asList(args));
        Process process = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String text = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
        if (process.waitFor() != 0) throw new IOException(text);
        return text;
    }

    private static boolean run(String model, MorphologyPrompt condition, Path dir, List<Input> inputs)
            throws Exception {
        boolean smoke = inputs == null;
        LlamaTurkishWrapper client = new LlamaTurkishWrapper(MODELS.get(model), condition);
        if (smoke) client.KeepAlive = "0";
        JsonObject meta = client.metadata();
        meta.addProperty("mode", smoke ? "smoke" : "benchmark");
        meta.addProperty("started", Instant.now().toString());
        meta.addProperty("java", System.getProperty("java.version"));
        meta.addProperty("commit", git("rev-parse", "HEAD"));
        meta.addProperty("dirty", !git("status", "--porcelain", "--", "pom.xml", "src",
                "Resources/Tests/cases3.xlsx").isEmpty());
        meta.addProperty("expected", smoke ? 1 : inputs.size());
        if (!smoke) {
            meta.addProperty("input", "Resources/Tests/cases3.xlsx");
            meta.addProperty("sha256", benchmarkHash());
        }
        save(dir.resolve("manifest.json"), meta);

        try (BufferedWriter out = Files.newBufferedWriter(dir.resolve("predictions.jsonl"),
                StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)) {
            if (smoke) {
                Prediction result = record(out, client, "smoke:1", "çiçekler");
                System.out.println(model + " " + result.status + " " + result.expression);
                return result.status == Status.ANALYSIS;
            }
            int count = 0;
            for (Input input : inputs) {
                Prediction result = record(out, client, input.id, input.token);
                if (result.status == Status.TRANSPORT_ERROR || result.status == Status.API_ERROR) {
                    throw new IOException("Incomplete run. Inspect " + input.id + " in " + dir);
                }
                if (++count % 100 == 0) System.out.println(model + " " + condition + " " + count + "/" + inputs.size());
            }
        }
        return true;
    }

    private static Prediction record(BufferedWriter out, LlamaTurkishWrapper client, String id, String token)
            throws IOException {
        Prediction prediction = client.predictOnce(token);
        JsonObject row = new JsonObject();
        row.addProperty("id", id);
        row.addProperty("token", token);
        row.add("prediction", JSON.toJsonTree(prediction));
        out.write(JSON.toJson(row));
        out.newLine();
        out.flush();
        return prediction;
    }
}
