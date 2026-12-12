package cybershieldmpi;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187
//
// Implementation: Sultan Majeed

public final class BatchBenchmarkCsvExporter {

    private BatchBenchmarkCsvExporter() {
        // Utility class.
    }

    /*
     * Call on rank 0 after all benchmark measurements pass verification.
     * CSV writing must remain outside the measured intervals.
     */
    public static Path export(
            Path destination,
            int ranks,
            int taskCount,
            int computers,
            int steps,
            int warmupPairs,
            double[] sequentialMillis,
            double[] mpjMillis,
            boolean[] mpjFirst) throws IOException {

        if (destination == null) {
            throw new IllegalArgumentException(
                    "CSV destination cannot be null.");
        }

        if (ranks < 1 || taskCount < 1 || ranks > taskCount
                || computers < 3 || steps < 0 || warmupPairs < 0) {

            throw new IllegalArgumentException(
                    "Invalid benchmark configuration.");
        }

        if (sequentialMillis == null
                || mpjMillis == null
                || mpjFirst == null) {

            throw new IllegalArgumentException(
                    "Measurement arrays cannot be null.");
        }

        // Copy measurements so the exported rows use a stable snapshot.
        double[] sequential = sequentialMillis.clone();
        double[] parallel = mpjMillis.clone();
        boolean[] order = mpjFirst.clone();

        if (sequential.length == 0
                || sequential.length != parallel.length
                || sequential.length != order.length) {

            throw new IllegalArgumentException(
                    "Measurement arrays must have equal, nonzero lengths.");
        }

        // Validate every row before creating the output file.
        for (int index = 0; index < sequential.length; index++) {
            if (!Double.isFinite(sequential[index])
                    || !Double.isFinite(parallel[index])
                    || sequential[index] <= 0
                    || parallel[index] <= 0) {

                throw new IllegalArgumentException(
                        "Run " + (index + 1)
                        + " must contain finite, positive timings.");
            }

            double speedup = sequential[index] / parallel[index];
            double efficiency = speedup / ranks * 100.0;

            if (!Double.isFinite(speedup)
                    || !Double.isFinite(efficiency)) {

                throw new IllegalArgumentException(
                        "Run " + (index + 1)
                        + " produces an invalid performance ratio.");
            }
        }

        Path output = destination.toAbsolutePath().normalize();
        if (output.getFileName() == null) {
            throw new IllegalArgumentException("The MPI benchmark destination must name a file.");
        }
        Path parent = Files.createDirectories(output.getParent());
        Path temporary = Files.createTempFile(parent, ".cybershield-mpi-benchmark-", ".csv");
        try {
            writeRows(temporary, ranks, taskCount, computers, steps, warmupPairs, sequential, parallel, order);
            return Files.move(temporary, output);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void writeRows(Path temporary, int ranks, int taskCount, int computers, int steps, int warmupPairs,
            double[] sequential, double[] parallel, boolean[] order) throws IOException {
        try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
            writer.write(
                    "run,first_mode,execution_mode,ranks,tasks,"
                    + "computers_per_task,steps_per_task,warmup_pairs,"
                    + "measured_pairs,sequential_ms,mpj_ms,"
                    + "run_speedup,run_efficiency_percent");
            writer.newLine();

            for (int index = 0; index < sequential.length; index++) {
                double speedup = sequential[index] / parallel[index];
                double efficiency = speedup / ranks * 100.0;

                writer.write(String.format(
                        Locale.ROOT,
                        "%d,%s,local_multicore,%d,%d,%d,%d,%d,%d,"
                        + "%.6f,%.6f,%.6f,%.6f",
                        index + 1,
                        order[index] ? "MPJ" : "Sequential",
                        ranks,
                        taskCount,
                        computers,
                        steps,
                        warmupPairs,
                        sequential.length,
                        sequential[index],
                        parallel[index],
                        speedup,
                        efficiency));

                writer.newLine();
            }
        }
    }
}