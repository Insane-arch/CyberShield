package cybershield;

/** Raw output bytes exclude line terminators. Truncated suffix bytes count towards dropped bytes. */
public record MpjOutputStats(long droppedLines, long droppedBytes, long truncatedLines,
        long observerDroppedLines, boolean observerStalled) {
    public MpjOutputStats(long droppedLines, long droppedBytes, long truncatedLines) {
        this(droppedLines, droppedBytes, truncatedLines, 0, false);
    }

    public static final MpjOutputStats NONE = new MpjOutputStats(0, 0, 0);
}
