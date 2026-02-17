package Wrappers.GoogleAnalyzer;

public class GoogleAnalyzerSegmenter {

    /**
     * Google analyzer çıktısındaki kökü (lemma/root) çıkarır.
     * Örn:
     *   (saat[NN]+...)  -> saat
     *   saat[NOMP]+...  -> saat
     */
    public String ExtractRoot(String analysisExpr) {
        if (analysisExpr == null) return null;

        String s = analysisExpr.trim();
        if (s.isEmpty()) return s;

        // Bazı çıktılar "(" ile başlıyor
        if (s.startsWith("(")) {
            s = s.substring(1).trim();
        }

        int idxBracket = s.indexOf('[');
        if (idxBracket > 0) {
            return s.substring(0, idxBracket).trim();
        }

        // Fallback: bracket yoksa + veya boşluğa kadar al
        int idxPlus = s.indexOf('+');
        if (idxPlus > 0) return s.substring(0, idxPlus).trim();

        int idxSpace = s.indexOf(' ');
        if (idxSpace > 0) return s.substring(0, idxSpace).trim();

        return s;
    }
}
