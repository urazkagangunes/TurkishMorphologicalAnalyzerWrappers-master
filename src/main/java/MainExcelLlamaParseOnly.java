import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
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
            System.out.println("--prompts FILE | --smoke DIR | --run llama|qwen|aya CONDITION DIR");
            System.out.println("Conditions: " + Arrays.toString(MorphologyPrompt.values()));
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
            List<Input> inputs = new LlamaParseOnlyRunner(BENCHMARK.toString()).loadInputs();
            if (inputs.size() != 28900) throw new IOException("Unexpected cases3 size: " + inputs.size());
            run(args[1], condition, newDirectory(args[3]), inputs);
        } else {
            throw new IllegalArgumentException("Unknown arguments. Run without arguments for usage.");
        }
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
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(BENCHMARK));
            StringBuilder hex = new StringBuilder();
            for (byte b : hash) hex.append(String.format(Locale.ROOT, "%02x", b));
            meta.addProperty("sha256", hex.toString());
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
