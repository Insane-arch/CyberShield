package cybershield;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Objects;

record MpjConfiguration(
        Path classes,
        int ranks,
        Duration timeout,
        Path machinesFile) {

    static final int COMPUTERS = 100;
    static final int STEPS = 99;
    static final int TASKS = 12;
    static final int MIN_RANKS = 1;
    static final int MAX_RANKS = TASKS;
    static final Duration DEFAULT_TIMEOUT =
            Duration.ofSeconds(60);

    MpjConfiguration(
            Path classes,
            int ranks,
            Duration timeout) {

        this(classes, ranks, timeout, null);
    }

    MpjConfiguration {
        classes = Objects.requireNonNull(classes)
                .toAbsolutePath().normalize();

        Objects.requireNonNull(timeout);

        if (ranks < MIN_RANKS || ranks > MAX_RANKS) {
            throw new IllegalArgumentException(
                    "Choose between 1 and 12 MPI ranks.");
        }

        if (timeout.isZero() || timeout.isNegative()
                || timeout.compareTo(
                        NativeProcessExecutor.MAXIMUM_TIMEOUT) > 0) {

            throw new IllegalArgumentException(
                    "MPI timeout must be positive and at most 24 hours.");
        }

        if (machinesFile != null) {
            machinesFile = machinesFile
                    .toAbsolutePath().normalize();

            if (!Files.isRegularFile(machinesFile)
                    || !Files.isReadable(machinesFile)) {

                throw new IllegalArgumentException(
                        "Select a readable MPI machines file.");
            }

            if (classes.getParent() == null) {
                throw new IllegalArgumentException(
                        "Select the collaborator out directory.");
            }
        }
    }

    boolean cluster() {
        return machinesFile != null;
    }

    String device() {
        return cluster() ? "niodev" : "multicore";
    }

    String executionLabel() {
        return cluster()
                ? "Physical MPI cluster"
                : "Local multicore";
    }

    Path workingDirectory() {
        return cluster()
                ? classes.getParent()
                : classes;
    }
}