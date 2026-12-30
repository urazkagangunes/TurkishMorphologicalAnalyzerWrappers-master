import Tests.ReviewTables;
import Wrappers.LlamaTurkish.LlamaTurkishWrapper;
import Wrappers.LlamaTurkish.MorphologyPrompt;
import com.google.gson.*;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

/** Offline design from checked-in prompts, model manifests and the headerless benchmark. */
final class LlmPlan {
    static final Path PUBLISHED = Paths.get("docs/llm/plan/llm-plan.json");
    private static final List<String> ALIASES = List.of("llama", "qwen", "aya");
    private static final List<String> CONDITIONS = List.of("ZERO", "ONE_A", "ONE_B", "ONE_C", "FEW_A", "FEW_B", "FEW_C");
    private final List<String> systems = new ArrayList<>();
    private final Map<String, String> digests = new LinkedHashMap<>();
    private final Map<String, String> requests = new LinkedHashMap<>();
    private final List<List<Object>> rows = new ArrayList<>();
    private final JsonObject design = new JsonObject();

    LlmPlan(int cases) throws IOException {
        if (cases != 28900) throw new IOException("The fixed LLM plan requires 28,900 inputs");
        design.addProperty("version", 1);
        design.addProperty("input", "Resources/Tests/cases3.xlsx");
        design.addProperty("sha256", MainExcelLlamaParseOnly.benchmarkHash());
        design.addProperty("inputs_per_condition", cases);
        design.addProperty("retries", 0);
        for (String alias : ALIASES) {
            String tag = MainExcelLlamaParseOnly.MODELS.get(alias);
            JsonObject archived;
            try (Reader reader = Files.newBufferedReader(Paths.get("docs/llm/smoke", alias, "manifest.json"))) {
                archived = JsonParser.parseReader(reader).getAsJsonObject();
            }
            String digest = archived.get("digest").getAsString();
            if (!tag.equals(archived.getAsJsonObject("requestTemplate").get("model").getAsString())
                    || !digest.matches("[0-9a-f]{64}")) throw new IOException("Wrong model manifest for " + alias);
            digests.put(tag, digest);
            for (String name : CONDITIONS) {
                MorphologyPrompt prompt = MorphologyPrompt.valueOf(name);
                String spec = alias + "/" + name;
                // Constructing a request is local. Never call metadata() or predictOnce() here.
                JsonObject template = new LlamaTurkishWrapper(tag, prompt).request("{{TOKEN}}");
                String hash = RunJournal.hash(BenchmarkRun.JSON.toJson(template));
                systems.add(spec);
                requests.put(spec, hash);
                rows.add(List.of(systems.size(), spec, tag, name, prompt.examples.size(), cases, digest, hash));
                if (!design.has("options")) design.add("options", template.get("options"));
            }
        }
        design.add("systems", BenchmarkRun.JSON.toJsonTree(systems));
        design.add("model_digests", BenchmarkRun.JSON.toJsonTree(digests));
        design.add("request_sha256", BenchmarkRun.JSON.toJsonTree(requests));
        design.addProperty("initial_requests", Math.multiplyExact(cases, systems.size()));
    }

    String[] specs() { return systems.toArray(new String[0]); }

    String json() {
        return new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create().toJson(design) + "\n";
    }

    void verifyFile(Path file) throws IOException {
        String saved = new String(Files.readAllBytes(file), StandardCharsets.UTF_8).replace("\r\n", "\n");
        if (!json().equals(saved)) throw new IOException("Benchmark, model or request differs from " + file);
    }

    void verifyRun(String alias, String condition, JsonObject meta) throws IOException {
        String spec = alias + "/" + condition;
        String tag = MainExcelLlamaParseOnly.MODELS.get(alias);
        if (!requests.containsKey(spec) || !new JsonPrimitive(digests.get(tag)).equals(meta.get("digest"))
                || !design.get("sha256").equals(meta.get("sha256"))
                || !design.get("inputs_per_condition").equals(meta.get("expected"))
                || !design.get("retries").equals(meta.get("retries"))
                || !new JsonPrimitive(condition).equals(meta.get("condition"))
                || !requests.get(spec).equals(RunJournal.hash(BenchmarkRun.JSON.toJson(meta.get("requestTemplate"))))) {
            throw new IOException("Run differs from the fixed LLM plan: " + spec);
        }
    }

    void export(Path out) throws IOException {
        RunJournal.writeOnce(out.resolve("llm-plan.json"), json());
        ReviewTables tables = new ReviewTables();
        tables.add("LlmPlan", List.of("order", "system", "model", "condition", "examples", "inputs",
                "model_digest", "request_sha256"), rows);
        tables.export(out);
    }
}
