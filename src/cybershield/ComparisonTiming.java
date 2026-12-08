package cybershield;

import java.time.Duration;

enum ComparisonTiming {
    COMPUTE("Computation"),
    GPU_TOTAL("CUDA including transfers"),
    PROCESS("Subprocess wall time");

    private final String label;

    ComparisonTiming(String label) {
        this.label = label;
    }

    double milliseconds(Duration duration) {
        return duration.toNanos() / 1_000_000.0;
    }

    static Duration fromMilliseconds(double milliseconds) {
        if (!Double.isFinite(milliseconds) || milliseconds < 0 || milliseconds * 1_000_000 > Long.MAX_VALUE) {
            throw new IllegalArgumentException("Invalid recorded timing.");
        }
        return Duration.ofNanos(Math.round(milliseconds * 1_000_000));
    }

    @Override public String toString() {
        return label;
    }
}
