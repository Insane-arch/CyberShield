package cybershield;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;

public final class CudaBenchmarkChecks {
    private CudaBenchmarkChecks() {}

    public static void main(String[] args) throws Exception {
        checkProgressChunks();
        if (List.of(args).contains("--native")) {
            checkNativeExports();
        }
        System.out.println("CUDA benchmark integration checks passed.");
    }

    private static void checkProgressChunks() {
        var config = new CudaBenchmarkConfig(3, 32, 1, 2, Optional.empty(), Optional.empty());
        var progress = new CudaBenchmarkProgress(config);
        progress.accept("Benchmark\r\nWarm-up ");
        require(progress.completed() == 0, "partial lines cannot increment progress");
        progress.accept("1/1 : PASS\r\n1   0.010000   0.050000   0.500000  0.0200x\r");
        require(progress.completed() == 1, "completed warm-up");
        progress.accept("\n2   0.010000   0.050000   0.500000  0.0200x\r\n");
        require(progress.completed() == 3, "two measured rows");
        progress.accept("2   0.010000   0.050000   0.500000  0.0200x\n");
        require(progress.completed() == 3, "duplicate progress row ignored");
    }

    private static void checkNativeExports() throws Exception {
        Path directory = Files.createTempDirectory("CyberShield benchmark checks (native) ");
        try {
            Path trials = directory.resolve("measured trials.csv");
            Path summary = directory.resolve("verified summary.csv");
            var config = new CudaBenchmarkConfig(3, 32, 1, 2, Optional.of(trials), Optional.of(summary));
            var completed = new CompletableFuture<NativeProcessResult>();
            var service = new CudaBenchmarkService(ProjectPaths.discover());
            var progress = new CudaBenchmarkProgress(config);
            SwingUtilities.invokeAndWait(() -> service.start(config, progress::accept, (result, failure) -> {
                if (!SwingUtilities.isEventDispatchThread()) {
                    completed.completeExceptionally(new AssertionError("Expected EDT completion."));
                } else if (failure == null) {
                    completed.complete(result);
                } else {
                    completed.completeExceptionally(failure);
                }
            }));
            var result = completed.get(30, TimeUnit.SECONDS);
            require(result.isSuccessful(), "native benchmark exit status");
            require(result.getStandardOutput().contains("ALL CUDA BENCHMARKS COMPLETED SUCCESSFULLY"),
                    "correctness footer");
            require(progress.completed() == config.totalExecutions(), "native progress for all executions");
            List<String> trialRows = Files.readAllLines(trials);
            List<String> summaryRows = Files.readAllLines(summary);
            require(trialRows.size() == 3 && summaryRows.size() == 2, "dual CSV exact row counts");
            require(stripQuotes(trialRows.get(1)).startsWith("1,3,2,32,1,")
                    && stripQuotes(trialRows.get(2)).startsWith("1,3,2,32,2,")
                    && trialRows.subList(1, 3).stream().allMatch(row -> stripQuotes(row).endsWith(",PASS")),
                    "trial rows preserve the measured workload and indices");
            require(stripQuotes(summaryRows.get(1)).startsWith("1,3,2,32,1,2,"),
                    "summary preserves the measured workload and warm-up count");
            try {
                service.run(config, chunk -> {});
                throw new AssertionError("A repeated export overwrote existing CSV files.");
            } catch (NativeProcessExecutor.NativeProcessException expected) {
                require(expected.getStandardOutput().contains("already exists"), "overwrite protection");
            }
            require(Files.readAllLines(trials).equals(trialRows)
                    && Files.readAllLines(summary).equals(summaryRows), "existing CSV content preserved");
        } finally {
            try (var paths = Files.walk(directory)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static String stripQuotes(String line) {
        return line.replace("\"", "");
    }

    private static void require(boolean valid, String label) {
        if (!valid) {
            throw new AssertionError(label);
        }
    }
}
