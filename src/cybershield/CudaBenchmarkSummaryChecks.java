package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.ToDoubleFunction;

public final class CudaBenchmarkSummaryChecks {
    private static final String HEADER = String.join(",",
            "Configuration", "Computers", "Steps", "BlockSize", "Warmups", "Trials",
            "CpuMinimumMs", "CpuMaximumMs", "CpuMeanMs", "CpuMedianMs", "CpuStdDevMs",
            "GpuSpreadMinimumMs", "GpuSpreadMaximumMs", "GpuSpreadMeanMs", "GpuSpreadMedianMs", "GpuSpreadStdDevMs",
            "GpuTotalMinimumMs", "GpuTotalMaximumMs", "GpuTotalMeanMs", "GpuTotalMedianMs", "GpuTotalStdDevMs",
            "SpeedupMinimum", "SpeedupMaximum", "SpeedupMean", "SpeedupMedian", "SpeedupStdDev",
            "MedianBasedSpeedup", "PerformanceWinner", "Correctness");
    private static final String ROW = "1,3,2,32,0,2"
            + ",1e-1,1e-1,0.10000000000000002,1e-1,0"
            + ",0.1,0.3,0.2,0.2,0.1"
            + ",0.5,0.7,0.6,0.6,0.1"
            + ",0.1429,0.2,0.17145,0.17145,0.02855"
            + ",0.16666666666666669,CPU,PASS";

    private CudaBenchmarkSummaryChecks() {}

    public static void main(String[] args) throws Exception {
        checkSummaryCsv();
        checkComparisons();
        if (List.of(args).contains("--native")) {
            checkActualStatistics();
        }
        System.out.println("CUDA benchmark summary checks passed.");
    }

    private static void checkSummaryCsv() throws Exception {
        Path path = Files.createTempFile("cybershield-summary-checks-", ".csv");
        try {
            Files.writeString(path, "\ufeff" + HEADER + "\r\n" + ROW);
            var summary = CudaBenchmarkSummaryCsv.read(path).get(0);
            require(summary.winner() == CudaBenchmarkSummary.Winner.CPU && summary.trials() == 2
                    && summary.cpu().mean() > summary.cpu().maximum(), "G17 and rounded mean retained");
            near(summary.gpuTotal().median(), 0.6, "GPU total median");
            near(summary.trialSpeedup().standardDeviation(), 0.02855, "ratio deviation");

            rejects(path, "header\n" + ROW, "header");
            rejects(path, HEADER + "\n" + ROW + ",extra", "columns");
            rejects(path, HEADER + "\n" + ROW + "\n" + ROW, "Duplicate");
            rejects(path, HEADER + "\n" + ROW.replace(",CPU,", ",GPU,"), "winner");
            rejects(path, HEADER + "\n" + ROW.replace("0.10000000000000002", "0.9"), "minimum and maximum");
            rejects(path, HEADER + "\n" + ROW.replace("0.02855", "-0.02"), "nonnegative");
            rejects(path, HEADER + "\n" + ROW.replace("PASS", "FAIL"), "correctness");
        } finally {
            Files.delete(path);
        }
    }

    private static void checkComparisons() {
        require(new CudaSummaryComparison(1, 0).ratio().isEmpty(), "zero comparison denominator");
        near(new CudaSummaryComparison(2, 4).difference(), 2, "difference direction");
        near(new CudaSummaryComparison(2, 4).ratio().orElseThrow(), 0.5, "CPU or GPU median ratio");
    }

    private static void checkActualStatistics() throws Exception {
        Path directory = Files.createTempDirectory("cybershield-native-summary-checks-");
        Path trialFile = directory.resolve("trials.csv");
        Path summaryFile = directory.resolve("summary.csv");
        try {
            var config = new CudaBenchmarkConfig(3, 32, 1, 3, Optional.of(trialFile), Optional.of(summaryFile));
            new CudaBenchmarkService(ProjectPaths.discover()).run(config, null);
            var trials = CudaBenchmarkTrialCsv.read(trialFile);
            var summary = CudaBenchmarkSummaryCsv.read(summaryFile).get(0);
            require(trials.size() == 3 && summary.trials() == 3 && summary.warmups() == 1,
                    "warm-up excluded from summaries and measured trial data");
            compareStats(trials, CudaBenchmarkTrial::cpuMilliseconds, summary.cpu());
            compareStats(trials, CudaBenchmarkTrial::gpuSpreadMilliseconds, summary.gpuSpread());
            compareStats(trials, CudaBenchmarkTrial::gpuTotalMilliseconds, summary.gpuTotal());
            compareStats(trials, CudaBenchmarkTrial::speedup, summary.trialSpeedup());
            near(summary.medianBasedSpeedup(), summary.cpu().median() / summary.gpuTotal().median(),
                    "median-based CPU/GPU speedup");
        } finally {
            Files.deleteIfExists(summaryFile);
            Files.deleteIfExists(trialFile);
            Files.delete(directory);
        }
    }

    private static void compareStats(List<CudaBenchmarkTrial> trials, ToDoubleFunction<CudaBenchmarkTrial> metric,
                                     CudaBenchmarkSummary.Statistics stats) {
        double[] values = trials.stream().mapToDouble(metric).sorted().toArray();
        double mean = Arrays.stream(values).average().orElseThrow();
        double variance = Arrays.stream(values).map(value -> (value - mean) * (value - mean))
                .average().orElseThrow();
        near(stats.minimum(), values[0], "minimum");
        near(stats.maximum(), values[2], "maximum");
        near(stats.mean(), mean, "mean");
        near(stats.median(), values[1], "median");
        near(stats.standardDeviation(), Math.sqrt(variance), "population standard deviation");
    }

    private static void rejects(Path path, String contents, String reason) throws IOException {
        Files.writeString(path, contents);
        try {
            CudaBenchmarkSummaryCsv.read(path);
        } catch (IOException expected) {
            require(expected.getMessage().contains(reason), "diagnostic for " + reason);
            return;
        }
        throw new AssertionError("Accepted invalid summary export: " + reason);
    }

    private static void near(double actual, double expected, String label) {
        require(Math.abs(actual - expected) <= 1e-10, label + ": " + actual + " vs " + expected);
    }

    private static void require(boolean valid, String label) {
        if (!valid) {
            throw new AssertionError(label);
        }
    }
}
