package cybershield;

import java.util.List;
import java.util.Objects;

record CpuTimingSeries(Kind kind, String mode, int workers, List<Long> elapsedNanos) {
    enum Kind { STEP, SCENARIO_BATCH }

    CpuTimingSeries {
        Objects.requireNonNull(kind);
        if (mode == null || mode.isBlank() || workers < 1) {
            throw new IllegalArgumentException("A timing series requires a mode and a positive worker count.");
        }
        elapsedNanos = List.copyOf(elapsedNanos);
        if (elapsedNanos.isEmpty() || elapsedNanos.stream().anyMatch(value -> value < 0)) {
            throw new IllegalArgumentException("A timing series requires nonnegative measured samples.");
        }
    }
}
