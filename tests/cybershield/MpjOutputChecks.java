package cybershield;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

public final class MpjOutputChecks {
    public static void main(String[] args) throws Exception {
        var observed = new ArrayList<String>();
        var limits = new MpjOutputLimits(2, 6, 256);
        var input = new ByteArrayInputStream(("old\r\n" + "x".repeat(9000) + "\nlast\né")
                .getBytes(StandardCharsets.UTF_8));
        var retained = MpjOutput.collect(input, limits, observed::add);
        check(retained.lines().equals(List.of("last", "é")), "The byte-limited window retained the wrong lines");
        check(retained.stats().equals(new MpjOutputStats(2, 9003, 1)), "Wrong dropped or truncated diagnostic accounting");
        check(observed.equals(List.of("old", "x".repeat(256), "last", "é")),
                "The line reader did not bound a long line or preserve UTF-8 and line edges");
        var required = new ByteArrayInputStream(("CS_GRAPH_RANK_V1 sample\n"
                + MpjGraphResult.CHECKPOINT_SAVED_PREFIX + "1\nignored\n"
                + MpjGraphResult.CHECKPOINT_SAVED_PREFIX + "2\nCaused by: fixture\n")
                .getBytes(StandardCharsets.UTF_8));
        check(MpjOutput.collect(required, new MpjOutputLimits(0, 0, 256), line -> {}).lines()
                .equals(List.of("CS_GRAPH_RANK_V1 sample", MpjGraphResult.CHECKPOINT_SAVED_PREFIX + "2",
                        "Caused by: fixture")), "Required records were evicted or checkpoint records were not coalesced");
        System.out.println("PASS: MPJ output retention line, byte and single-line limits.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
