package cybershield;

/** Retention limits for launcher output, measured before UTF-8 decoding. */
public record MpjOutputLimits(int maxLines, int maxBytes, int maxLineBytes) {
    public static final MpjOutputLimits DEFAULT = new MpjOutputLimits(512, 256 * 1024, 8192);

    public MpjOutputLimits {
        if (maxLines < 0 || maxLines > 4096 || maxBytes < 0 || maxBytes > 4 * 1024 * 1024
                || maxLineBytes < 256 || maxLineBytes > 64 * 1024) {
            throw new IllegalArgumentException("Invalid MPI diagnostic retention limits.");
        }
    }
}
