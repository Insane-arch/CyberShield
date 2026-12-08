package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

public final class CudaOptimizationChecks {
    private static final String HEADER = "Configuration,Computers,Steps,BlockSize,Warmups,Trials,BaselineCpuMedianMs,OptimizedCpuMedianMs,BaselineGpuSpreadMedianMs,OptimizedGpuSpreadMedianMs,GpuSpreadReductionPercent,BaselineGpuTotalMedianMs,OptimizedGpuTotalMedianMs,GpuTotalTimeSavedMs,GpuTotalReductionPercent,GpuAccelerationFactor,BaselineGpuTotalStdDevMs,OptimizedGpuTotalStdDevMs,BaselineMedianBasedSpeedup,OptimizedMedianBasedSpeedup,BaselineWinner,OptimizedWinner,PerformanceStatus,Correctness";
    private static final String REGRESSED =
            "1,3,2,32,2,5,1,1,1,1.5,-50,2,3,-1,-50,0.666667,0.2,0.25,0.5,0.333333,CPU,CPU,REGRESSED,PASS";

    private CudaOptimizationChecks() {}

    public static void main(String[] args) throws Exception {
        checkArchivedFormat();
        checkSummaryPair();
        if (List.of(args).contains("--native")) {
            checkScriptRoundTrip();
        }
        System.out.println("CUDA optimization comparison checks passed.");
    }

    private static void checkArchivedFormat() throws IOException {
        Path file = Files.createTempFile("cybershield-optimization-checks-", ".csv");
        try {
            Files.writeString(file, "\ufeff" + HEADER + "\r\n" + REGRESSED);
            var comparison = CudaOptimizationCsv.read(file).get(0);
            require(comparison.status() == CudaOptimizationComparison.Status.REGRESSED
                    && comparison.gpuTotalReductionPercent() == -50 && comparison.gpuTotalTimeSavedMs() == -1,
                    "legacy export retains negative savings");
            rejects(file, REGRESSED.replace("REGRESSED", "IMPROVED"), "status");
            rejects(file, REGRESSED.replace("PASS", "FAIL"), "correctness");
            rejects(file, REGRESSED.replace(",0.666667,", ",NaN,"), "finite");
            rejects(file, REGRESSED + "\n" + REGRESSED, "Duplicate");
        } finally {
            Files.delete(file);
        }
    }

    private static void checkSummaryPair() {
        var original = new CudaBenchmarkSummary.Statistics(2, 2, 2, 2, 0);
        var faster = new CudaBenchmarkSummary.Statistics(1, 1, 1, 1, 0);
        var config = new CudaSimulationConfig(3, 2, 32);
        var before = new CudaBenchmarkSummary(1, config, 1, 2,
                original, original, original, original, 1, CudaBenchmarkSummary.Winner.TIE);
        var after = new CudaBenchmarkSummary(1, config, 1, 2,
                original, faster, faster, original, 2, CudaBenchmarkSummary.Winner.GPU);
        var result = CudaOptimizationComparison.compareSummaries(List.of(before), List.of(after)).get(0);
        require(result.status() == CudaOptimizationComparison.Status.IMPROVED && result.gpuTotalTimeSavedMs() == 1
                && result.gpuSpreadReductionPercent() == 50 && result.gpuTotalReductionPercent() == 50
                && result.gpuAccelerationFactor() == 2, "paired performance calculations");
        var differentTrials = new CudaBenchmarkSummary(1, config, 1, 3,
                original, faster, faster, original, 2, CudaBenchmarkSummary.Winner.GPU);
        try {
            CudaOptimizationComparison.compareSummaries(List.of(before), List.of(differentTrials));
        } catch (IllegalArgumentException expected) {
            require(expected.getMessage().contains("differs"), "configuration mismatch diagnostic");
            return;
        }
        throw new AssertionError("Accepted a different benchmark trial count.");
    }

    private static void checkScriptRoundTrip() throws Exception {
        Path directory = Files.createTempDirectory("CyberShield optimization (native) ");
        Path summary = directory.resolve("measured summary.csv");
        Path copy = directory.resolve("copied summary.csv");
        Path comparison = directory.resolve("script comparison.csv");
        try {
            var paths = ProjectPaths.discover();
            var config = new CudaBenchmarkConfig(3, 32, 0, 1, Optional.empty(), Optional.of(summary));
            new CudaBenchmarkService(paths).run(config, null);
            Files.copy(summary, copy);
            new NativeProcessExecutor().executeChecked(List.of("powershell.exe", "-NoProfile", "-NonInteractive",
                    "-File", paths.getCudaComparisonScript().toString(), "-BaselineCsvPath", summary.toString(),
                    "-OptimizedCsvPath", copy.toString(), "-ComparisonCsvPath", comparison.toString()),
                    paths.getProjectRoot());
            var rows = CudaOptimizationCsv.read(comparison);
            require(rows.size() == 1 && rows.get(0).status() == CudaOptimizationComparison.Status.UNCHANGED
                    && rows.get(0).gpuAccelerationFactor() == 1, "script export and A/A comparison");
        } finally {
            Files.deleteIfExists(comparison);
            Files.deleteIfExists(copy);
            Files.deleteIfExists(summary);
            Files.delete(directory);
        }
    }

    private static void rejects(Path file, String rows, String reason) throws IOException {
        Files.writeString(file, HEADER + "\n" + rows);
        try {
            CudaOptimizationCsv.read(file);
        } catch (IOException expected) {
            require(expected.getMessage().contains(reason), "diagnostic for " + reason);
            return;
        }
        throw new AssertionError("Accepted invalid optimization CSV: " + reason);
    }

    private static void require(boolean valid, String label) {
        if (!valid) {
            throw new AssertionError(label);
        }
    }
}
