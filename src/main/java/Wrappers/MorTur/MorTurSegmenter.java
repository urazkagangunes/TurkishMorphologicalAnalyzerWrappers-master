package Wrappers.MorTur;

import java.util.Map;

import static java.util.Map.entry;

public class MorTurSegmenter {

    // Bare-form projection of the lexical symbols in MorTur f74b32c.
    // See docs/llm/mortur-roots.md for the mapping, source files and limitations.
    private static final Map<String, String> BARE = Map.ofEntries(
            entry("rP", "p"), entry("rT", "t"), entry("rK", "k"), entry("rÇ", "ç"),
            entry("synIn", "ı"), entry("synİn", "i"), entry("synUn", "u"), entry("synÜn", "ü"),
            entry("synIv", "ı"), entry("synİv", "i"), entry("synUv", "u"),
            entry("ncI", "ı"), entry("ncİ", "i"), entry("ncU", "u"), entry("ncÜ", "ü"),
            entry("E", "e"), entry("rEİ", ""), entry("rEÜ", ""), entry("rAI", ""), entry("rAU", ""));

    /** Decode only the lexical stem. A malformed or unsupported symbol leaves the root unavailable. */
    public String ExtractRoot(String expr) {
        if (expr == null) return null;
        int tag = expr.indexOf('<');
        String stem = (tag < 0 ? expr : expr.substring(0, tag)).trim();
        if (stem.indexOf('{') < 0) return stem.indexOf('}') < 0 ? stem : null;
        StringBuilder bare = new StringBuilder(stem.length());
        for (int i = 0; i < stem.length();) {
            char ch = stem.charAt(i++);
            if (ch == '}') return null;
            if (ch != '{') {
                bare.append(ch);
                continue;
            }
            int end = stem.indexOf('}', i);
            if (end < 0) return null;
            String symbol = stem.substring(i, end);
            i = end + 1;
            if (symbol.equals("DOUB")) {
                // Lexical convention: hakk{DOUB} -> hak, af{DOUB} -> af.
                int n = bare.length();
                if (i != stem.length() || n == 0) return null;
                if (n > 1 && bare.charAt(n - 1) == bare.charAt(n - 2)) bare.setLength(n - 1);
            } else {
                String value = BARE.get(symbol);
                if (value == null) return null;
                bare.append(value);
            }
        }
        return bare.length() == 0 ? null : bare.toString();
    }
}
