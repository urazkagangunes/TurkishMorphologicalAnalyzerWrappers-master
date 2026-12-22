import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Prediction;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Status;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.*;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;

/** One model and condition per benchmark run. Never start a benchmark on a default IDE launch. */
public class MainExcelLlamaParseOnly {
    private static final Path BENCHMARK = Paths.get("Resources/Tests/cases3.xlsx");
    private static final Gson JSON = new GsonBuilder().disableHtmlEscaping().create();
    private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    static final Map<String, String> MODELS = Map.of(
            "llama", "llama3.1:8b", "qwen", "qwen3:4b-instruct", "aya", "aya-expanse:8b");

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.out.println("--prompts FILE | --smoke DIR | --run llama|qwen|aya CONDITION DIR | --score DIR FILE");
            System.out.println("--analyzer SYSTEM DIR [RESOURCE] | --tables OUT DIR... | --surface SYSTEM FORMAT FILE DIR [RESOURCE]");
            System.out.println("Conditions: " + Arrays.toString(MorphologyPrompt.values()));
        } else if (args.length >= 3 && args[0].equals("--tables")) {
            List<Input> inputs = benchmarkInputs();
            List<BenchmarkRun> runs = new ArrayList<>();
            for (int i = 2; i < args.length; i++) runs.add(BenchmarkRun.replay(Paths.get(args[i]), inputs));
            BenchmarkRun.tables(runs).export(newDirectory(args[1]));
        } else if ((args.length == 3 || args.length == 4) && args[0].equals("--analyzer")) {
            List<Input> inputs = benchmarkInputs();
            JsonObject meta = benchmarkMeta(new JsonObject(), inputs.size());
            IExternalMorphologicalAnalyzer system = analyzer(meta, args[1], args.length == 4 ? args[3] : null);
            BenchmarkRun.run(Paths.get(args[2]), meta, inputs, null, system);
        } else if ((args.length == 5 || args.length == 6) && args[0].equals("--surface")) {
            JsonObject meta = metadata(new JsonObject(), "surface");
            IExternalMorphologicalAnalyzer system = analyzer(meta, args[1], args.length == 6 ? args[5] : null);
            SurfaceRun.run(Paths.get(args[4]), meta, args[2], Paths.get(args[3]), system);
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
                ok &= smoke(model, Files.createDirectory(out.resolve(model)));
            }
            if (!ok) throw new IOException("Inspect smoke predictions before any benchmark.");
        } else if (args.length == 4 && args[0].equals("--run") && MODELS.containsKey(args[1])) {
            MorphologyPrompt condition = MorphologyPrompt.valueOf(args[2]);
            List<Input> inputs = benchmarkInputs();
            LlamaTurkishWrapper client = new LlamaTurkishWrapper(MODELS.get(args[1]), condition);
            JsonObject meta = benchmarkMeta(client.metadata(), inputs.size());
            BenchmarkRun.run(Paths.get(args[3]), meta, inputs, client::predictOnce, null);
        } else {
            throw new IllegalArgumentException("Unknown arguments. Run without arguments for usage.");
        }
    }

    private static List<Input> benchmarkInputs() throws IOException {
        List<Input> inputs = new LlamaParseOnlyRunner(BENCHMARK.toString()).loadInputs();
        if (inputs.size() != 28900) throw new IOException("Unexpected cases3 size: " + inputs.size());
        return inputs;
    }

    static String benchmarkHash() throws IOException {
        return RunJournal.hash(BENCHMARK);
    }

    static void score(Path dir, Path output, List<Input> inputs) throws Exception {
        BenchmarkRun.replay(dir, inputs).score(output);
    }

    private static IExternalMorphologicalAnalyzer analyzer(JsonObject meta, String name, String resource) throws IOException {
        meta.addProperty("analyzer", name);
        meta.addProperty("batch", name.equals("itu") ? 1 : 256);
        if (resource != null) {
            Path path = Paths.get(resource).toAbsolutePath().normalize();
            meta.addProperty("resource", path.getFileName().toString());
            meta.addProperty("resource_sha256", RunJournal.hash(path));
            String folder = path.getParent().toString(), file = path.getFileName().toString();
            switch (name) {
                case "sak": return new Wrappers.Sak.SakOfflineWrapper(path.toString());
                case "trmorph": return new Wrappers.TRMorph.TRMorphWrapper(folder, file);
                case "google": return new Wrappers.GoogleAnalyzer.GoogleAnalyzerWrapper(folder, file);
                case "mortur":
                    Wrappers.MorTur.MorTurWrapper wrapper = new Wrappers.MorTur.MorTurWrapper(folder, file);
                    wrapper.KeepTempFiles = false;
                    return wrapper;
            }
        } else {
            switch (name) {
                case "dilbaz": return new Wrappers.Dilbaz.DilbazWrapper(new MorphologicalAnalysis.FsmMorphologicalAnalyzer());
                case "zemberek": return new Wrappers.Zemberek.ZemberekWrapper();
                case "itu":
                    meta.addProperty("requestDelayMs", 2000);
                    return new Wrappers.ITU.ITUWebWrapper(2000);
            }
        }
        throw new IllegalArgumentException("Use dilbaz, zemberek, itu, sak FILE or trmorph/google/mortur LAUNCHER");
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

    private static JsonObject benchmarkMeta(JsonObject meta, int expected) throws Exception {
        meta.addProperty("input", "Resources/Tests/cases3.xlsx");
        meta.addProperty("sha256", benchmarkHash());
        meta.addProperty("expected", expected);
        return metadata(meta, "benchmark");
    }

    private static JsonObject metadata(JsonObject meta, String mode) throws Exception {
        meta.addProperty("mode", mode);
        meta.addProperty("journal", 1);
        meta.addProperty("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        meta.addProperty("arch", System.getProperty("os.arch"));
        meta.addProperty("processors", Runtime.getRuntime().availableProcessors());
        meta.addProperty("maxHeap", Runtime.getRuntime().maxMemory());
        StringBuilder source = new StringBuilder(RunJournal.hash(Paths.get("pom.xml")));
        try (java.util.stream.Stream<Path> paths = Files.walk(Paths.get("src/main/java"))) {
            for (Path file : (Iterable<Path>) paths.filter(p -> p.toString().endsWith(".java")).sorted()::iterator) {
                source.append(file).append(RunJournal.hash(file));
            }
        }
        meta.addProperty("source_sha256", RunJournal.hash(source.toString()));
        meta.addProperty("started", Instant.now().toString());
        meta.addProperty("java", System.getProperty("java.version"));
        meta.addProperty("commit", git("rev-parse", "HEAD"));
        meta.addProperty("dirty", !git("status", "--porcelain", "--", "pom.xml", "src",
                "Resources/Tests/cases3.xlsx").isEmpty());
        return meta;
    }

    private static boolean smoke(String model, Path dir) throws Exception {
        LlamaTurkishWrapper client = new LlamaTurkishWrapper(MODELS.get(model), MorphologyPrompt.FEW_A);
        client.KeepAlive = "0";
        JsonObject meta = metadata(client.metadata(), "smoke");
        meta.remove("journal");
        meta.addProperty("expected", 1);
        save(dir.resolve("manifest.json"), meta);
        try (BufferedWriter out = Files.newBufferedWriter(dir.resolve("predictions.jsonl"),
                StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW)) {
            Prediction result = record(out, client, "smoke:1", "çiçekler");
            System.out.println(model + " " + result.status + " " + result.expression);
            return result.status == Status.ANALYSIS;
        }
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
