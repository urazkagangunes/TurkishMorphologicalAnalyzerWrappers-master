package Wrappers.LlamaTurkish;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Ollama adapter shared by the Llama, Qwen and Aya conditions. */
public class LlamaTurkishWrapper implements IExternalMorphologicalAnalyzer {
    private static final String LOCAL = "http://127.0.0.1:11434";
    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");
    private static final Pattern ANALYSIS = Pattern.compile(
            "[^+\\s^]+(?:\\+[A-Z0-9]+(?:\\^DB)?)*\\+[A-Z0-9]+");

    private final String baseUrl;
    private final String modelName;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final MorphologyPrompt prompt;

    // The legacy Analyze interface can retry transport failures. The paper runner uses predictOnce.
    public boolean Debug = false;
    public String KeepAlive = "15m";
    public int MaxRetries = 2;

    public LlamaTurkishWrapper(String modelName) {
        this(modelName, MorphologyPrompt.FEW_A);
    }

    public LlamaTurkishWrapper(String modelName, MorphologyPrompt prompt) {
        this(LOCAL, modelName, 5000, 180000, prompt);
    }

    public LlamaTurkishWrapper(String baseUrl, String modelName, int connectTimeoutMs, int readTimeoutMs) {
        this(baseUrl, modelName, connectTimeoutMs, readTimeoutMs, MorphologyPrompt.FEW_A);
    }

    public LlamaTurkishWrapper(String baseUrl, String modelName, int connectTimeoutMs,
                               int readTimeoutMs, MorphologyPrompt prompt) {
        this.baseUrl = baseUrl.replaceFirst("/+$", "");
        this.modelName = modelName;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.prompt = prompt;
    }

    @Override public void Init() { }

    @Override public String systemName() {
        return modelName + "/" + prompt.name();
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        if (words == null) return new WordAnalyses[0];
        WordAnalyses[] results = new WordAnalyses[words.size()];
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            Prediction prediction = predictOnce(word);
            for (int j = 0; j < MaxRetries && prediction.status == Status.TRANSPORT_ERROR; j++) {
                prediction = predictOnce(word);
            }
            if (Debug) System.out.println(modelName + " " + word + " " + prediction.status + " " + prediction.raw);
            results[i] = prediction.asAnalysis(word);
        }
        return results;
    }

    public JsonObject request(String token) {
        JsonObject body = new JsonObject();
        body.addProperty("model", modelName);
        body.addProperty("stream", false);
        body.addProperty("keep_alive", KeepAlive);
        body.addProperty("format", "json");
        body.addProperty("system", MorphologyPrompt.SYSTEM);
        body.addProperty("prompt", prompt.user(token));
        JsonObject options = new JsonObject();
        options.addProperty("temperature", 0);
        options.addProperty("top_p", 1);
        options.addProperty("seed", 42);
        options.addProperty("num_ctx", 2048);
        options.addProperty("num_predict", 96);
        body.add("options", options);
        return body;
    }

    /** Capture the selected installation only. Do not export local paths or unrelated model names. */
    public JsonObject metadata() throws IOException {
        JsonObject info = new JsonObject();
        info.addProperty("ollama", api("/api/version", null).get("version").getAsString());
        for (JsonElement item : api("/api/tags", null).getAsJsonArray("models")) {
            JsonObject model = item.getAsJsonObject();
            if (modelName.equals(model.get("name").getAsString())) {
                info.add("digest", model.get("digest"));
                info.add("details", model.get("details"));
                break;
            }
        }
        if (!info.has("digest")) throw new IOException("Ollama model not installed: " + modelName);
        JsonObject body = new JsonObject();
        body.addProperty("model", modelName);
        JsonObject show = api("/api/show", body);
        for (String field : List.of("template", "parameters", "system", "capabilities")) {
            if (show.has(field)) info.add(field, show.get(field));
        }
        info.addProperty("condition", prompt.name());
        info.addProperty("connectTimeoutMs", connectTimeoutMs);
        info.addProperty("readTimeoutMs", readTimeoutMs);
        info.addProperty("retries", 0);
        info.add("requestTemplate", request("{{TOKEN}}"));
        return info;
    }

    public enum Status { ANALYSIS, ABSTAINED, INVALID_EXPRESSION, INVALID_JSON, INVALID_SCHEMA,
                         TRUNCATED, API_ERROR, TRANSPORT_ERROR }

    public static final class Prediction {
        public final Status status;
        public final String raw;
        public final String expression;
        public final String root;
        public final String error;

        public WordAnalyses asAnalysis(String word) {
            WordParse[] parses = status == Status.ANALYSIS
                    ? new WordParse[]{new WordParse(expression, root)} : new WordParse[0];
            WordAnalyses analysis = new WordAnalyses(word, parses);
            analysis.RawExpression = status == Status.ANALYSIS ? expression : "";
            analysis.OriginalObj = this;
            return analysis;
        }

        private Prediction(Status status, String raw, String expression, String error) {
            this.status = status;
            this.raw = raw;
            this.expression = expression;
            this.root = status == Status.ANALYSIS
                    ? expression.substring(0, expression.indexOf('+')).toLowerCase(TURKISH) : null;
            this.error = error;
        }
    }

    public Prediction predictOnce(String token) {
        String raw;
        try {
            raw = exchange("/api/generate", request(token));
        } catch (IOException e) {
            return new Prediction(Status.TRANSPORT_ERROR, null, null, e.getMessage());
        }
        return decode(raw);
    }

    public static Prediction decode(String raw) {
        String content;
        try {
            JsonObject outer = JsonParser.parseString(raw).getAsJsonObject();
            if (outer.has("error")) return new Prediction(Status.API_ERROR, raw, null, outer.get("error").getAsString());
            if (outer.has("done_reason") && "length".equals(outer.get("done_reason").getAsString())) {
                return new Prediction(Status.TRUNCATED, raw, null, "done_reason=length");
            }
            if (!outer.has("done") || !outer.get("done").getAsBoolean()
                    || !(outer.get("response") instanceof JsonPrimitive)
                    || !outer.getAsJsonPrimitive("response").isString()) {
                return new Prediction(Status.API_ERROR, raw, null, "Incomplete Ollama response");
            }
            content = outer.get("response").getAsString();
        } catch (RuntimeException ex) {
            return new Prediction(Status.API_ERROR, raw, null, ex.getMessage());
        }

        // Read through the entire value before a schema rejection can hide malformed JSON.
        try (JsonReader syntax = new JsonReader(new StringReader(content))) {
            syntax.setStrictness(Strictness.STRICT);
            syntax.skipValue();
            if (syntax.peek() != JsonToken.END_DOCUMENT) {
                return new Prediction(Status.INVALID_JSON, raw, null, "Trailing JSON");
            }
        } catch (IOException | IllegalStateException ex) {
            return new Prediction(Status.INVALID_JSON, raw, null, ex.getMessage());
        }
        // No extraction of fenced fragments, type coercion or silently overwritten duplicate keys.
        Boolean parsed = null;
        String expression = null;
        try (JsonReader reader = new JsonReader(new StringReader(content))) {
            reader.setStrictness(Strictness.STRICT);
            if (reader.peek() != JsonToken.BEGIN_OBJECT) return badSchema(raw);
            reader.beginObject();
            while (reader.hasNext()) {
                String key = reader.nextName();
                if (key.equals("parsed") && parsed == null && reader.peek() == JsonToken.BOOLEAN) {
                    parsed = reader.nextBoolean();
                } else if (key.equals("expression") && expression == null && reader.peek() == JsonToken.STRING) {
                    expression = reader.nextString();
                } else {
                    return badSchema(raw);
                }
            }
            reader.endObject();
            if (reader.peek() != JsonToken.END_DOCUMENT || parsed == null || expression == null) return badSchema(raw);
        } catch (IOException | IllegalStateException ex) {
            return new Prediction(Status.INVALID_JSON, raw, null, ex.getMessage());
        }
        if (!parsed && expression.isEmpty()) return new Prediction(Status.ABSTAINED, raw, "", null);
        if (!parsed || !ANALYSIS.matcher(expression).matches()
                || expression.regionMatches(true, 0, "root+", 0, 5)) {
            return new Prediction(Status.INVALID_EXPRESSION, raw, expression, "Inconsistent parsed flag or invalid notation");
        }
        return new Prediction(Status.ANALYSIS, raw, expression, null);
    }

    private static Prediction badSchema(String raw) {
        return new Prediction(Status.INVALID_SCHEMA, raw, null, "Expected parsed:boolean and expression:string only");
    }

    private JsonObject api(String path, JsonObject body) throws IOException {
        JsonObject obj = JsonParser.parseString(exchange(path, body)).getAsJsonObject();
        if (obj.has("error")) throw new IOException(obj.get("error").getAsString());
        return obj;
    }

    private String exchange(String path, JsonObject body) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        try {
            connection.setConnectTimeout(connectTimeoutMs);
            connection.setReadTimeout(readTimeoutMs);
            if (body != null) {
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
                byte[] data = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(data.length);
                try (OutputStream out = connection.getOutputStream()) { out.write(data); }
            }
            int code = connection.getResponseCode();
            try (InputStream in = code >= 200 && code < 300
                    ? connection.getInputStream() : connection.getErrorStream()) {
                if (in == null) throw new IOException("HTTP " + code);
                return new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
        } finally {
            connection.disconnect();
        }
    }
}
