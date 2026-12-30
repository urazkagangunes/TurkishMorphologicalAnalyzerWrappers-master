package Tests;

import Tools.StringHelper;
import Wrappers.WordAnalyses;
import Wrappers.WordParse;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** One case and one system. The original oracle and the additional measures stay separate. */
public final class BenchmarkScore {
    public static final List<String> CATEGORIES = List.of("IS_OA", "IS_UU", "IS_UUU", "IS_BILES",
            "IS_BI_SI", "IS_CA", "IS_ST", "IS_SD", "F_SD", "F_GUD", "F_GUDO", "IS_UD", "F_UD", "IS_KG");
    private static final Set<String> COVERAGE_ONLY = Set.of("IS_OA", "IS_BILES", "IS_CA");
    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    public final boolean hasReference;
    public final boolean sourceMissing;
    public final int candidates;
    public final boolean firstMatch;
    public final boolean anyMatch;
    public final boolean benchmarkPass;
    // Original array positions for the audit. -1 means no matching root or no reference.
    public final int normalizedIndex;
    public final int oracleIndex;

    public static boolean hasReference(String category) {
        if (!CATEGORIES.contains(category)) throw new IllegalArgumentException("Unsupported category: " + category);
        return !COVERAGE_ONLY.contains(category);
    }

    public static String token(TestCase input) {
        return hasReference(input.CategoryID) ? input.Column2 : input.Column1;
    }

    public static BenchmarkScore evaluate(TestCase input, WordAnalyses analysis) {
        String reference = hasReference(input.CategoryID) ? input.Column1 : null;
        if (hasReference(input.CategoryID) && blank(reference)) {
            throw new IllegalArgumentException("Missing reference: " + input.getCaseName());
        }
        return new BenchmarkScore(analysis, reference, "IS_BI_SI".equals(input.CategoryID) ? 2 : 0);
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    public static String normalize(String value) {
        return Normalizer.normalize(value.trim(), Normalizer.Form.NFC).toLowerCase(TURKISH);
    }

    private static boolean usable(WordParse parse) {
        return parse != null && (!blank(parse.Expression) || !blank(parse.Root));
    }

    public static int candidateCount(WordAnalyses analysis) {
        int count = 0;
        if (analysis != null && analysis.Parses != null) {
            for (WordParse parse : analysis.Parses) if (usable(parse)) count++;
        }
        return count;
    }

    BenchmarkScore(WordAnalyses analysis, String reference, int tolerance) {
        WordParse[] parses = analysis == null ? null : analysis.Parses;
        hasReference = reference != null;
        sourceMissing = analysis != null && analysis.status() == WordAnalyses.Status.SOURCE_MISSING;
        String expected = hasReference ? normalize(reference) : null;
        String alternate = hasReference && tolerance > 0 ? StringHelper.RemoveLastChars(reference, tolerance) : null;
        // The legacy coverage-only oracle tested array length, even for placeholder slots.
        boolean pass = !hasReference && parses != null && parses.length > 0;
        int count = 0;
        int normalized = -1, oracle = -1;
        if (parses != null) {
            for (int i = 0; i < parses.length; i++) {
                WordParse parse = parses[i];
                if (!usable(parse)) continue;
                count++;
                if (!hasReference || blank(parse.Root)) continue;
                if (oracle < 0 && (parse.Root.equals(reference) || parse.Root.equals(alternate))) {
                    pass = true;
                    oracle = i;
                }
                if (normalized < 0 && expected.equals(normalize(parse.Root))) normalized = i;
            }
        }
        candidates = count;
        normalizedIndex = normalized;
        oracleIndex = oracle;
        firstMatch = normalized == 0;
        anyMatch = normalized >= 0;
        benchmarkPass = pass;
    }
}
