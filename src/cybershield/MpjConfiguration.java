package cybershield;

import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;

record MpjConfiguration(Path classes, int ranks, Duration timeout) {
    static final int COMPUTERS = 100;
    static final int STEPS = 99;
    static final int TASKS = 12;
    static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(60);

    MpjConfiguration {
        classes = Objects.requireNonNull(classes).toAbsolutePath().normalize();
        Objects.requireNonNull(timeout);
        if (timeout.isZero() || timeout.isNegative() || timeout.compareTo(NativeProcessExecutor.MAXIMUM_TIMEOUT) > 0) {
            throw new IllegalArgumentException("MPI process timeout must be positive and at most 24 hours.");
        }
    }
}
