package Wrappers;

import java.io.BufferedReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

import static Wrappers.AnalyzerOutputException.Kind.*;

/** Foma and HFST emit one blank-line-delimited block per input occurrence. */
public final class TransducerOutput {
    private static final Pattern WEIGHT = Pattern.compile("[-+]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)(?:[eE][-+]?\\d+)?");
    private TransducerOutput() { }

    private static boolean tagged(String expr) {
        int tag = expr.indexOf('<');
        if (tag < 1 || expr.indexOf('>') < tag || expr.contains("+?")) return false;
        while (tag < expr.length()) {
            if (expr.charAt(tag) != '<') return false;
            int end = expr.indexOf('>', tag);
            if (end <= tag + 1) return false;
            String name = expr.substring(tag + 1, end);
            if (name.indexOf('<') >= 0 || name.trim().isEmpty()) return false;
            tag = end + 1;
        }
        return true;
    }

    public static WordAnalyses[] read(BufferedReader reader, List<String> words,
                                      boolean hfst, Function<String, String> root) throws IOException {
        WordAnalyses[] results = new WordAnalyses[words.size()];
        int i = 0;
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.trim().isEmpty()) continue;
            if (i == words.size()) throw new AnalyzerOutputException(MISALIGNED_OUTPUT, null, "Extra block", line);
            String word = words.get(i);
            StringBuilder raw = new StringBuilder();
            List<WordParse> parses = new ArrayList<>();
            boolean unknown = false;
            do {
                String[] fields = line.split("\t", -1);
                if (fields.length < 2 || fields.length > (hfst ? 3 : 2)) {
                    throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Invalid transducer columns", line);
                }
                if (!word.equals(fields[0])) {
                    throw new AnalyzerOutputException(MISALIGNED_OUTPUT, word, "Wrong echo at input " + (i + 1), line);
                }
                if (raw.length() > 0) raw.append('\n');
                raw.append(line);
                String expr = fields[1].trim();
                String weight = fields.length == 3 ? fields[2].trim() : null;
                boolean marker = "+?".equals(weight);
                if (weight != null && !marker && !WEIGHT.matcher(weight).matches()) {
                    throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Invalid weight", line);
                }
                if (unknown || (marker && !expr.equals(word)) || ((!parses.isEmpty()) && (marker || expr.equals("+?")))) {
                    throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Inconsistent unknown marker", line);
                }
                unknown = marker || expr.equals("+?");
                if (!unknown) {
                    if (!tagged(expr)) {
                        throw new AnalyzerOutputException(MALFORMED_OUTPUT, word, "Missing lexical form or tag", line);
                    }
                    parses.add(new WordParse(expr, root.apply(expr)));
                }
                line = reader.readLine();
            } while (line != null && !line.trim().isEmpty());
            WordAnalyses row = unknown ? WordAnalyses.noResult(word, WordAnalyses.Status.UNKNOWN, raw.toString())
                    : new WordAnalyses(word, parses.toArray(new WordParse[0]));
            if (!unknown) row.RawExpression = raw.toString();
            results[i++] = row;
        }
        if (i != words.size()) throw new AnalyzerOutputException(MISSING_OUTPUT, words.get(i), "Missing block at input " + (i + 1), null);
        return results;
    }
}
