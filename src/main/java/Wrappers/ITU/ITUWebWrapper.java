package Wrappers.ITU;

import Wrappers.AnalyzerOutputException;
import Wrappers.IExternalMorphologicalAnalyzer;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;
import org.apache.http.Header;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import org.jsoup.Jsoup;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static Wrappers.AnalyzerOutputException.Kind.*;

public class ITUWebWrapper implements IExternalMorphologicalAnalyzer {
    private static final String URL = "http://tools.nlp.itu.edu.tr/MorphAnalyzer";
    private final int delayMs;
    private String session;

    public ITUWebWrapper(int millisecondsBetweenRequests) {
        delayMs = millisecondsBetweenRequests;
    }

    public ITUWebWrapper() { this(0); }

    @Override public void Init() { }

    @Override public WordAnalyses[] Analyze(List<String> words) {
        FetchSessionID();
        WordAnalyses[] results = new WordAnalyses[words.size()];
        for (int i = 0; i < words.size(); i++) {
            String word = words.get(i);
            results[i] = parse(word, FetchWord(word));
        }
        return results;
    }

    static WordAnalyses parse(String word, String[] fields) {
        if (fields.length == 0) throw new AnalyzerOutputException(MISSING_OUTPUT, word, "Empty ITU result", null);
        String raw = String.join(" ", fields);
        WordParse[] parses = new WordParse[fields.length];
        for (int i = 0; i < fields.length; i++) {
            String expr = fields[i];
            if (expr.equals("+?") || expr.equals(word + "+?")) {
                if (fields.length != 1) throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Mixed ITU unknown marker", raw);
                return WordAnalyses.noResult(word, WordAnalyses.Status.UNKNOWN, raw);
            }
            int plus = expr.indexOf('+');
            if (plus <= 0 || expr.endsWith("+") || expr.contains("++") || expr.contains("+?")) {
                throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Invalid ITU candidate", raw);
            }
            parses[i] = new WordParse(expr, expr.substring(0, plus));
        }
        WordAnalyses result = new WordAnalyses(word, parses);
        result.RawExpression = raw;
        return result;
    }

    static String[] output(String word, String html) {
        Elements areas = Jsoup.parse(html).select("textarea");
        if (areas.size() != 2) throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Unexpected ITU page", null);
        String text = areas.get(1).wholeText().trim();
        if (text.isEmpty()) throw new AnalyzerOutputException(MISSING_OUTPUT, word, "Empty ITU output area", null);
        String[] lines = text.split("\\R");
        if (lines.length != 1) throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Unexpected ITU line count", text);
        String[] parts = text.split("\\s+", 2);
        if (!parts[0].equals(word)) throw new AnalyzerOutputException(MISALIGNED_OUTPUT, word, "Different ITU token", text);
        if (parts.length != 2) throw new AnalyzerOutputException(MISSING_OUTPUT, word, "Missing ITU expression", text);
        return parts[1].split("\\s+");
    }

    protected void FetchSessionID() {
        session = null;
        post(null);
        if (session == null) throw new IllegalStateException("No ITU session cookie");
    }

    protected String[] FetchWord(String word) {
        return output(word, post(word));
    }

    private String post(String word) {
        try {
            if (delayMs > 0) Thread.sleep(delayMs);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("ITU request interrupted", e);
        }
        HttpPost request = new HttpPost(URL);
        request.setConfig(RequestConfig.custom().setConnectTimeout(15000).setSocketTimeout(60000).build());
        if (word != null) {
            request.setHeader("Cookie", "JSESSIONID=" + session);
            request.setEntity(new UrlEncodedFormEntity(List.of(new BasicNameValuePair("input", word),
                    new BasicNameValuePair("output", "")), StandardCharsets.UTF_8));
        }
        try (CloseableHttpClient client = HttpClients.createDefault();
             CloseableHttpResponse response = client.execute(request)) {
            int code = response.getStatusLine().getStatusCode();
            if (code != 200) throw new IOException("ITU HTTP " + code);
            if (word == null) {
                for (Header cookie : response.getHeaders("Set-Cookie")) {
                    String pair = cookie.getValue().split(";", 2)[0].trim();
                    if (pair.startsWith("JSESSIONID=") && pair.length() > 11) session = pair.substring(11);
                }
                return "";
            }
            if (response.getEntity() == null) throw new IOException("Missing ITU response body");
            return EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
