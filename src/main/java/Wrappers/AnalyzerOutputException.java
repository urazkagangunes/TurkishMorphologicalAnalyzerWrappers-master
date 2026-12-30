package Wrappers;

/** Invalid or incomplete evidence stops a batch before any of its results are scored. */
public final class AnalyzerOutputException extends RuntimeException {
    public enum Kind { MALFORMED_OUTPUT, MISALIGNED_OUTPUT, MISSING_OUTPUT, MISSING_SOURCE }

    public final Kind kind;
    public final String token;
    public final String evidence;

    public AnalyzerOutputException(Kind kind, String token, String reason, String evidence) {
        super(kind + " for " + token + ": " + reason);
        this.kind = kind;
        this.token = token;
        this.evidence = evidence == null ? null : evidence.substring(0, Math.min(1000, evidence.length()));
    }
}
