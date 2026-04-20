package Wrappers.LlamaTurkish;

import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import com.google.gson.*;
import com.google.gson.stream.JsonReader;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

public class LlamaTurkishWrapper implements IExternalMorphologicalAnalyzer {

    private final String baseUrl;
    private final String modelName;
    private final int connectTimeoutMs;
    private final int readTimeoutMs;
    private final Gson gson;

    public boolean Debug = false;
    public String KeepAlive = "15m";
    public int MaxRetries = 2;

    public LlamaTurkishWrapper(String modelName) {
        this("http://localhost:11434", modelName, 5000, 180000);
    }

    public LlamaTurkishWrapper(String baseUrl, String modelName, int connectTimeoutMs, int readTimeoutMs) {
        this.baseUrl = trimTrailingSlash(baseUrl);
        this.modelName = modelName;
        this.connectTimeoutMs = connectTimeoutMs;
        this.readTimeoutMs = readTimeoutMs;
        this.gson = new GsonBuilder().disableHtmlEscaping().create();
    }

    @Override
    public void Init() {
        // no-op
    }

    @Override
    public WordAnalyses[] Analyze(List<String> words) {
        if (words == null) return new WordAnalyses[0];

        WordAnalyses[] results = new WordAnalyses[words.size()];

        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            results[i] = analyzeSingleWordWithRetry(word);
        }

        return results;
    }

    private WordAnalyses analyzeSingleWordWithRetry(String word) {
        Exception lastEx = null;

        for (int attempt = 0; attempt <= MaxRetries; attempt++) {
            try {
                return analyzeSingleWord(word);
            } catch (Exception ex) {
                lastEx = ex;

                if (Debug) {
                    System.out.println("[LLAMA ERROR] word=" + word + " attempt=" + attempt);
                    ex.printStackTrace();
                }
            }
        }

        if (Debug && lastEx != null) {
            System.out.println("[LLAMA FINAL FAIL] word=" + word + " -> " + lastEx.getMessage());
        }

        return emptyAnalysis(word);
    }

    private WordAnalyses analyzeSingleWord(String word) throws IOException {
        LlamaMorphResponse payload = callOllama(word);

        if (payload == null) {
            return emptyAnalysis(word);
        }

        String expr = sanitizeExpression(payload.expression);

        // Model bilmiyorsa boş dönsün
        if (payload.parsed == null || !payload.parsed) {
            return emptyAnalysis(word);
        }

        // Expression yoksa parse kabul etmiyoruz
        if (isBlank(expr)) {
            return emptyAnalysis(word);
        }

        // Placeholder / uydurma kalıp gelirse kabul etme
        String exprLower = expr.toLowerCase(Locale.ROOT);
        if (exprLower.startsWith("root+") || exprLower.equals("root")) {
            return emptyAnalysis(word);
        }

        // Analyzer-style görünmüyorsa kabul etme
        if (!expr.contains("+")) {
            return emptyAnalysis(word);
        }

        String root = extractRootFromExpression(expr);
        if (isBlank(root)) {
            root = toLowerCaseTr(word == null ? "" : word.trim());
        }

        WordParse parse = new WordParse(expr);
        parse.Root = root;

        WordAnalyses wa = new WordAnalyses(word, new WordParse[]{parse});
        wa.RawExpression = expr;
        wa.OriginalObj = payload;
        return wa;
    }

    private LlamaMorphResponse callOllama(String word) throws IOException {
        JsonObject request = new JsonObject();
        request.addProperty("model", modelName);
        request.addProperty("stream", false);
        request.addProperty("keep_alive", KeepAlive);
        request.addProperty("format", "json");
        request.addProperty("system", buildSystemPrompt());
        request.addProperty("prompt", buildUserPrompt(word));

        JsonObject options = new JsonObject();
        options.addProperty("temperature", 0);
        options.addProperty("top_p", 1);
        options.addProperty("num_predict", 96);
        request.add("options", options);

        String rawResponse = postJson(baseUrl + "/api/generate", gson.toJson(request));

        JsonObject outer = parseObjectLenient(rawResponse);
        String doneReason = getString(outer, "done_reason");
        String content = getString(outer, "response");

        if (Debug) {
            System.out.println("[LLAMA] word=" + word);
            System.out.println("[LLAMA] raw outer=" + rawResponse);
            System.out.println("[LLAMA] done_reason=" + doneReason);
            System.out.println("[LLAMA] content=" + content);
        }

        if ("length".equalsIgnoreCase(doneReason)) {
            throw new IOException("Generation truncated (done_reason=length)");
        }

        if (isBlank(content)) {
            throw new IOException("Ollama response content boş");
        }

        String cleaned = extractJsonObject(content);

        if (Debug) {
            System.out.println("[LLAMA] cleaned=" + cleaned);
        }

        if (isBlank(cleaned)) {
            throw new IOException("Temizlenmiş JSON boş");
        }

        JsonObject obj = parseObjectLenient(cleaned);
        return gson.fromJson(obj, LlamaMorphResponse.class);
    }

    private String buildSystemPrompt() {
        return ""
                + "You are a Turkish morphological analyzer.\n"
                + "Analyze exactly one token.\n"
                + "Return ONLY valid JSON.\n"
                + "Do not write markdown.\n"
                + "Do not write explanations.\n"
                + "Do not invent placeholders like root+...\n"
                + "If you are not confident, return parsed=false and expression=\"\".\n"
                + "If analyzable, return one best analyzer-style expression like root+TAG+TAG+TAG.\n"
                + "For plausible proper nouns or foreign names used as Turkish tokens, "
                + "you may use root+NOUN+PROP+A3SG+PNON+NOM.\n";
    }

    //Zero-Shot-ish
    /*private String buildUserPrompt(String word) {
        StringBuilder sb = new StringBuilder();
        sb.append("Return exactly one JSON object with this shape:\n");
        sb.append("{\"parsed\":true,\"expression\":\"ahenk+NOUN+A3SG+PNON+NOM\"}\n\n");
        sb.append("Rules:\n");
        sb.append("1) If analyzable, set parsed=true and fill expression.\n");
        sb.append("2) If not analyzable or not reliable, set parsed=false and expression=\"\".\n");
        sb.append("3) JSON object only.\n");
        sb.append("4) No prose.\n\n");
        sb.append("Token:\n");
        sb.append(word == null ? "" : word);
        return sb.toString();
    }*/
    /*
    private String buildUserPrompt(String word) {
        StringBuilder sb = new StringBuilder();

        sb.append("Return exactly one JSON object with this shape:\n");
        sb.append("{\"parsed\":true,\"expression\":\"ahenk+NOUN+A3SG+PNON+NOM\"}\n\n");

        sb.append("Example:\n");
        sb.append("Token: geldim\n");
        sb.append("Output: {\"parsed\":true,\"expression\":\"gel+VERB+POS+PAST+A1SG\"}\n\n");

        sb.append("Now analyze this token:\n");
        sb.append(word == null ? "" : word);
        sb.append("\n\n");

        sb.append("Rules:\n");
        sb.append("1) If analyzable, set parsed=true and fill expression.\n");
        sb.append("2) If not analyzable or not reliable, set parsed=false and expression=\"\".\n");
        sb.append("3) JSON object only.\n");
        sb.append("4) No prose.\n");

        return sb.toString();
    }
     */

    //Few-Shot
    private String buildUserPrompt(String word) {
        StringBuilder sb = new StringBuilder();

        sb.append("Return exactly one JSON object with this shape:\n");
        sb.append("{\"parsed\":true,\"expression\":\"ahenk+NOUN+A3SG+PNON+NOM\"}\n\n");

        sb.append("Examples:\n");

        sb.append("Token: ahenk\n");
        sb.append("Output: {\"parsed\":true,\"expression\":\"ahenk+NOUN+A3SG+PNON+NOM\"}\n\n");

        sb.append("Token: geldim\n");
        sb.append("Output: {\"parsed\":true,\"expression\":\"gel+VERB+POS+PAST+A1SG\"}\n\n");

        sb.append("Token: kıvılcım\n");
        sb.append("Output: {\"parsed\":true,\"expression\":\"kıvılcım+NOUN+A3SG+PNON+NOM\"}\n\n");

        sb.append("Token: evlerde\n");
        sb.append("Output: {\"parsed\":true,\"expression\":\"ev+NOUN+A3PL+PNON+LOC\"}\n\n");

        sb.append("Token: açlık\n");
        sb.append("Output: {\"parsed\":true,\"expression\":\"aç+ADJ^DB+NOUN+NESS+A3SG+P3SG+NOM\"}\n\n");

        sb.append("Token: ağcık\n");
        sb.append("Output: {\"parsed\":true,\"expression\":\"ağ+NOUN+A3SG+PNON+NOM^DB+NOUN+DIM+A3SG+P3SG+NOM\"}\n\n");

        sb.append("Token: xqzt\n");
        sb.append("Output: {\"parsed\":false,\"expression\":\"\"}\n\n");

        sb.append("Now analyze this token:\n");
        sb.append(word == null ? "" : word);
        sb.append("\n\n");

        sb.append("Rules:\n");
        sb.append("1) If analyzable, set parsed=true and fill expression.\n");
        sb.append("2) If not analyzable or not reliable, set parsed=false and expression=\"\".\n");
        sb.append("3) Use a real root, never a placeholder like root.\n");
        sb.append("4) Return only one JSON object.\n");
        sb.append("5) No prose.\n");

        return sb.toString();
    }

    private WordAnalyses emptyAnalysis(String word) {
        WordAnalyses wa = new WordAnalyses(word, new WordParse[0]);
        wa.RawExpression = "";
        return wa;
    }

    private String sanitizeExpression(String expr) {
        if (expr == null) return "";
        String s = expr.trim();
        s = s.replace('\n', ' ').replace('\r', ' ').trim();
        s = s.replaceAll("\\s*\\+\\s*", "+");
        s = s.replaceAll("\\s{2,}", " ");
        return s;
    }

    private String extractRootFromExpression(String expr) {
        if (isBlank(expr)) return "";
        int idx = expr.indexOf('+');
        String root = idx > 0 ? expr.substring(0, idx).trim() : expr.trim();
        return toLowerCaseTr(root);
    }

    private String postJson(String endpoint, String json) throws IOException {
        HttpURLConnection conn = (HttpURLConnection) new URL(endpoint).openConnection();
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(connectTimeoutMs);
        conn.setReadTimeout(readTimeoutMs);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");

        try (OutputStream os = conn.getOutputStream()) {
            os.write(json.getBytes(StandardCharsets.UTF_8));
        }

        int status = conn.getResponseCode();
        InputStream is = (status >= 200 && status < 300) ? conn.getInputStream() : conn.getErrorStream();
        String body = readFully(is);
        conn.disconnect();

        if (status < 200 || status >= 300) {
            throw new IOException("Ollama HTTP " + status + " -> " + body);
        }

        return body;
    }

    private String readFully(InputStream is) throws IOException {
        if (is == null) return "";
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = is.read(buf)) != -1) {
            baos.write(buf, 0, n);
        }
        return baos.toString(StandardCharsets.UTF_8.name());
    }

    private String extractJsonObject(String s) {
        if (s == null) return null;

        String cleaned = s.trim();

        if (cleaned.startsWith("```")) {
            cleaned = cleaned.replace("```json", "").replace("```", "").trim();
        }

        int objStart = cleaned.indexOf('{');
        int objEnd = cleaned.lastIndexOf('}');
        if (objStart >= 0 && objEnd > objStart) {
            return cleaned.substring(objStart, objEnd + 1);
        }

        return cleaned;
    }

    private JsonObject parseObjectLenient(String s) throws IOException {
        JsonElement el = parseLenient(s);
        if (!el.isJsonObject()) {
            throw new IOException("JSON object bekleniyordu");
        }
        return el.getAsJsonObject();
    }

    private JsonElement parseLenient(String s) throws IOException {
        try {
            JsonReader reader = new JsonReader(new StringReader(s));
            reader.setLenient(true);
            return JsonParser.parseReader(reader);
        } catch (Exception ex) {
            throw new IOException("JSON parse hatası: " + ex.getMessage(), ex);
        }
    }

    private String getString(JsonObject obj, String field) {
        if (obj == null || !obj.has(field) || obj.get(field).isJsonNull()) return null;
        return obj.get(field).getAsString();
    }

    private String toLowerCaseTr(String s) {
        return s.toLowerCase(Locale.forLanguageTag("tr-TR"));
    }

    private boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    private String trimTrailingSlash(String s) {
        if (s == null) return "";
        while (s.endsWith("/")) {
            s = s.substring(0, s.length() - 1);
        }
        return s;
    }

    private static class LlamaMorphResponse {
        Boolean parsed;
        String expression;
    }
}