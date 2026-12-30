import Tests.LlamaParseOnlyRunner;
import Tests.LlamaParseOnlyRunner.Input;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Prediction;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper.Status;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import Wrappers.Sak.SakMPWrapper;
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
            System.out.println("--suite ROOT SYSTEM... (e.g. dilbaz llama/ZERO qwen/ONE_A)");
            System.out.println("--llm-plan OUT (offline) | --llm-tables ROOT OUT (offline replay of 21 completed logs)");
            System.out.println("--llm-suite ROOT (starts or resumes the full 21-condition experiment)");
            System.out.println("--surface-tables OUT DIR1 DIR2 [DIR...]");
            System.out.println("--mortur-rescore OUT (offline, archived expressions only)");
            System.out.println("--sakmp-check OUT FST (only ten fixed inputs) | --analyzer sakmp DIR FST");
            System.out.println("--benchmark-lexicons OUT (offline membership check only)");
            System.out.println("--wordlist-lexicons OUT (offline membership of inferred bases)");
            System.out.println("Conditions: " + Arrays.toString(MorphologyPrompt.values()));
        } else if (args.length == 3 && args[0].equals("--sakmp-check")) {
            JsonObject meta = metadata(new JsonObject(), "sakmp-check");
            meta.remove("journal");
            try (IExternalMorphologicalAnalyzer system = analyzer(meta, "sakmp", args[2])) {
                SakMPCheck.run(newDirectory(args[1]), meta, system);
            }
        } else if (args.length == 2 && args[0].equals("--wordlist-lexicons")) {
            BenchmarkLexicons.wordListSnapshot(newDirectory(args[1]));
        } else if (args.length == 2 && args[0].equals("--benchmark-lexicons")) {
            BenchmarkLexicons.snapshot(benchmarkInputs(), newDirectory(args[1]));
        } else if (args.length == 2 && args[0].equals("--mortur-rescore")) {
            MorTurRescore.compare(benchmarkInputs(), Paths.get("docs/llm/archive/mortur"))
                    .export(newDirectory(args[1]));
        } else if (args.length == 2 && args[0].equals("--llm-plan")) {
            LlmPlan plan = new LlmPlan(benchmarkInputs().size());
            plan.export(newDirectory(args[1]));
        } else if (args.length == 3 && args[0].equals("--llm-tables")) {
            List<Input> inputs = benchmarkInputs();
            LlmPlan plan = new LlmPlan(inputs.size());
            plan.verifyFile(LlmPlan.PUBLISHED);
            List<BenchmarkRun> runs = new ArrayList<>();
            for (String spec : plan.specs()) {
                BenchmarkRun run = BenchmarkRun.replay(Paths.get(args[1], spec.replace('/', '-')), inputs);
                run.verifyPlan(plan, spec);
                runs.add(run);
            }
            BenchmarkRun.tables(runs).export(newDirectory(args[2]));
        } else if (args.length == 2 && args[0].equals("--llm-suite")) {
            List<Input> inputs = benchmarkInputs();
            LlmPlan plan = new LlmPlan(inputs.size());
            plan.verifyFile(LlmPlan.PUBLISHED);
            suite(Paths.get(args[1]), plan.specs(), inputs, plan);
        } else if (args.length >= 3 && args[0].equals("--suite")) {
            suite(Paths.get(args[1]), Arrays.copyOfRange(args, 2, args.length), benchmarkInputs(), null);
        } else if (args.length >= 4 && args[0].equals("--surface-tables")) {
            SurfaceComparison.compare(Arrays.copyOfRange(args, 2, args.length)).export(newDirectory(args[1]));
        } else if (args.length >= 3 && args[0].equals("--tables")) {
            List<Input> inputs = benchmarkInputs();
            List<BenchmarkRun> runs = new ArrayList<>();
            for (int i = 2; i < args.length; i++) runs.add(BenchmarkRun.replay(Paths.get(args[i]), inputs));
            BenchmarkRun.tables(runs).export(newDirectory(args[1]));
        } else if ((args.length == 3 || args.length == 4) && args[0].equals("--analyzer")) {
            List<Input> inputs = benchmarkInputs();
            JsonObject meta = benchmarkMeta(new JsonObject(), inputs.size());
            try (IExternalMorphologicalAnalyzer system = analyzer(meta, args[1], args.length == 4 ? args[3] : null)) {
                BenchmarkRun.run(Paths.get(args[2]), meta, inputs, null, system);
            }
        } else if ((args.length == 5 || args.length == 6) && args[0].equals("--surface")) {
            JsonObject meta = metadata(new JsonObject(), "surface");
            try (IExternalMorphologicalAnalyzer system = analyzer(meta, args[1], args.length == 6 ? args[5] : null)) {
                SurfaceRun.run(Paths.get(args[4]), meta, args[2], Paths.get(args[3]), system);
            }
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
            runLlm(args, benchmarkInputs(), null);
        } else {
            throw new IllegalArgumentException("Unknown arguments. Run without arguments for usage.");
        }
    }

    private static void runLlm(String[] args, List<Input> inputs, LlmPlan fixed) throws Exception {
        MorphologyPrompt condition = MorphologyPrompt.valueOf(args[2]);
        LlamaTurkishWrapper client = new LlamaTurkishWrapper(MODELS.get(args[1]), condition);
        JsonObject meta = benchmarkMeta(client.metadata(), inputs.size());
        if (fixed != null) fixed.verifyRun(args[1], args[2], meta);
        BenchmarkRun.run(Paths.get(args[3]), meta, inputs, client::predictOnce, null);
    }

    /** Explicit selection only. Validate the whole plan before invoking any system. */
    private static void suite(Path root, String[] specs, List<Input> inputs, LlmPlan fixed) throws Exception {
        Map<String, String[]> commands = new LinkedHashMap<>();
        for (String spec : specs) {
            String[] parts = spec.split("=", 2);
            String[] model = parts[0].split("/", -1);
            String label = parts[0].replace('/', '-');
            String folder = root.resolve(label).toString();
            String[] cmd;
            if (model.length == 2 && MODELS.containsKey(model[0]) && parts.length == 1) {
                cmd = new String[]{"--run", model[0], MorphologyPrompt.valueOf(model[1]).name(), folder};
            } else if (List.of("dilbaz", "zemberek", "itu").contains(label) && parts.length == 1) {
                cmd = new String[]{"--analyzer", label, folder};
            } else if (List.of("sak", "sakmp", "trmorph", "google", "mortur").contains(label)
                    && parts.length == 2 && Files.isRegularFile(Paths.get(parts[1]))) {
                cmd = new String[]{"--analyzer", label, folder, parts[1]};
            } else throw new IllegalArgumentException("Invalid suite entry: " + spec);
            if (commands.put(label, cmd) != null) throw new IllegalArgumentException("Repeated system: " + label);
        }
        Files.createDirectories(root);
        JsonObject plan = new JsonObject();
        plan.add("systems", JSON.toJsonTree(specs));
        plan.addProperty("source_sha256", sourceHash());
        plan.addProperty("sha256", benchmarkHash());
        if (fixed != null) plan.addProperty("llm_plan_sha256", RunJournal.hash(fixed.json()));
        RunJournal.writeOnce(root.resolve("plan.json"), PRETTY.toJson(plan) + "\n");
        List<BenchmarkRun> runs = new ArrayList<>();
        for (Map.Entry<String, String[]> entry : commands.entrySet()) {
            Path dir = root.resolve(entry.getKey());
            String[] command = entry.getValue();
            if (!Files.isRegularFile(dir.resolve("tables.xlsx"))) {
                if (command[0].equals("--run")) runLlm(command, inputs, fixed);
                else main(command);
            }
            BenchmarkRun run = BenchmarkRun.replay(dir, inputs);
            run.verifySelection(command, plan.get("source_sha256").getAsString());
            if (fixed != null) run.verifyPlan(fixed, command[1] + "/" + command[2]);
            runs.add(run);
        }
        BenchmarkRun.tables(runs).export(root.resolve("comparison"));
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

    private static void library(JsonObject meta, Class<?> source) throws Exception {
        Path jar = Paths.get(source.getProtectionDomain().getCodeSource().getLocation().toURI());
        meta.addProperty("artifact", jar.getFileName().toString());
        if (Files.isRegularFile(jar)) meta.addProperty("artifact_sha256", RunJournal.hash(jar));
    }

    private static IExternalMorphologicalAnalyzer analyzer(JsonObject meta, String name, String resource) throws Exception {
        meta.addProperty("analyzer", name);
        meta.addProperty("analyzer_evidence", 1);
        meta.addProperty("batch", name.equals("itu") ? 1 : 256);
        if (resource != null) {
            Path path = Paths.get(resource).toAbsolutePath().normalize();
            meta.addProperty("resource", path.getFileName().toString());
            meta.addProperty("resource_sha256", RunJournal.hash(path));
            String folder = path.getParent().toString(), file = path.getFileName().toString();
            switch (name) {
                case "sak": return new Wrappers.Sak.SakOfflineWrapper(path.toString());
                case "sakmp":
                    meta.addProperty("artifact", "TurkishMorphology.so");
                    meta.addProperty("artifact_sha256", RunJournal.hash(path.resolveSibling("TurkishMorphology.so")));
                    meta.addProperty("worker_sha256", RunJournal.hash(SakMPWrapper.WORKER));
                    return new SakMPWrapper(path, meta);
                case "trmorph": return new Wrappers.TRMorph.TRMorphWrapper(folder, file);
                case "google": return new Wrappers.GoogleAnalyzer.GoogleAnalyzerWrapper(folder, file);
                case "mortur":
                    Wrappers.MorTur.MorTurWrapper wrapper = new Wrappers.MorTur.MorTurWrapper(folder, file);
                    wrapper.KeepTempFiles = false;
                    return wrapper;
            }
        } else {
            switch (name) {
                case "dilbaz":
                    library(meta, MorphologicalAnalysis.FsmMorphologicalAnalyzer.class);
                    return new Wrappers.Dilbaz.DilbazWrapper(new MorphologicalAnalysis.FsmMorphologicalAnalyzer());
                case "zemberek":
                    library(meta, zemberek.morphology.TurkishMorphology.class);
                    return new Wrappers.Zemberek.ZemberekWrapper();
                case "itu":
                    meta.addProperty("requestDelayMs", 2000);
                    return new Wrappers.ITU.ITUWebWrapper(2000);
            }
        }
        throw new IllegalArgumentException("Use dilbaz, zemberek, itu, sak FILE, sakmp FST, trmorph FST, google PY or an installed launcher");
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

    private static String sourceHash() throws IOException {
        StringBuilder source = new StringBuilder(RunJournal.hash(Paths.get("pom.xml")));
        try (java.util.stream.Stream<Path> paths = Files.walk(Paths.get("src/main/java"))) {
            for (Path file : (Iterable<Path>) paths.filter(p -> p.toString().endsWith(".java")).sorted()::iterator) {
                source.append(file).append(RunJournal.hash(file));
            }
        }
        return RunJournal.hash(source.toString());
    }

    private static JsonObject metadata(JsonObject meta, String mode) throws Exception {
        meta.addProperty("mode", mode);
        meta.addProperty("journal", 1);
        meta.addProperty("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        meta.addProperty("arch", System.getProperty("os.arch"));
        meta.addProperty("processors", Runtime.getRuntime().availableProcessors());
        meta.addProperty("maxHeap", Runtime.getRuntime().maxMemory());
        meta.addProperty("source_sha256", sourceHash());
        meta.addProperty("started", Instant.now().toString());
        meta.addProperty("java", System.getProperty("java.version"));
        meta.addProperty("commit", git("rev-parse", "HEAD"));
        meta.addProperty("dirty", !git("status", "--porcelain", "--", "pom.xml", "src", "scripts/google_morph_checked.py",
                "scripts/sakmp_worker.py", "Resources/Tests/cases3.xlsx").isEmpty());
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
