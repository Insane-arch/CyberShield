package cybershield;

/** Raw output bytes exclude line terminators. Truncated suffix bytes count towards dropped bytes. */
public record MpjOutputStats(long droppedLines, long droppedBytes, long truncatedLines) {
    public static final MpjOutputStats NONE = new MpjOutputStats(0, 0, 0);
}
