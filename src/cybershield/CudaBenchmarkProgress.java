package cybershield;

import java.util.regex.Pattern;

/** Interprets the benchmark script's per-execution progress lines. */
final class CudaBenchmarkProgress {
    private static final Pattern WARMUP = Pattern.compile("Warm-up (\\d+)/(\\d+)\\s*:\\s*PASS");
    private static final Pattern TRIAL = Pattern.compile(
            "(\\d+)\\s+\\d+\\.\\d+\\s+\\d+\\.\\d+\\s+\\d+\\.\\d+\\s+\\d+\\.\\d+x");

    private final CudaBenchmarkConfig config;
    private final StringBuilder pending = new StringBuilder();
    private int warmups;
    private int trials;

    CudaBenchmarkProgress(CudaBenchmarkConfig config) {
        this.config = config;
    }

    void accept(String chunk) {
        pending.append(chunk);
        int start = 0;
        int end;
        while ((end = pending.indexOf("\n", start)) >= 0) {
            acceptLine(pending.substring(start, end).strip());
            start = end + 1;
        }
        pending.delete(0, start);
    }

    int completed() {
        return warmups + trials;
    }

    String description() {
        return "Warm-ups " + warmups + "/" + config.warmups()
                + " · Measured trials " + trials + "/" + config.trials();
    }

    private void acceptLine(String line) {
        var warmup = WARMUP.matcher(line);
        if (warmup.matches() && warmup.group(2).equals(Integer.toString(config.warmups()))
                && warmup.group(1).equals(Integer.toString(warmups + 1))
                && warmups < config.warmups()) {
            warmups++;
            return;
        }
        var trial = TRIAL.matcher(line);
        if (trial.matches() && warmups == config.warmups() && trials < config.trials()
                && trial.group(1).equals(Integer.toString(trials + 1))) {
            trials++;
        }
    }
}
