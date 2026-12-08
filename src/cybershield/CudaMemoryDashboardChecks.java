package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class CudaMemoryDashboardChecks {
    private static final Path RESULTS = Path.of("docs/benchmarks/cuda-memory-comparison.csv");

    private CudaMemoryDashboardChecks() {}

    public static void main(String[] args) throws Exception {
        checkCsv();
        checkCalculations();
        System.out.println("CUDA memory dashboard checks passed.");
    }

    private static void checkCsv() throws Exception {
        var original = CudaMemoryComparisonCsv.read(RESULTS);
        require(original.size() == 24, "all verified metrics loaded");
        require(original.stream().filter(value -> value.metric() == CudaMemoryComparison.Metric.PROPAGATION
                && value.workload().simulation().steps() == 0 && value.reductionPercent().isEmpty()).count() == 2,
                "zero-step relative change remains unavailable");

        var lines = Files.readAllLines(RESULTS);
        var header = lines.get(0);
        var allocation = lines.get(1);
        Path fixture = Files.createTempFile("cybershield-memory-comparison-", ".csv");
        try {
            rejected(fixture, List.of(header, allocation, allocation), "more than once");
            rejected(fixture, List.of(header, allocation.replace("AllocationMs", "UnknownMs")), "Unknown memory metric");
            var badReduction = allocation.substring(0, allocation.lastIndexOf(",") + 1) + "\"9999\"";
            rejected(fixture, List.of(header, badReduction), "Reported savings");
        } finally {
            Files.delete(fixture);
        }
    }

    private static void checkCalculations() throws Exception {
        var archive = CudaMemoryComparisonCsv.read(RESULTS);
        var inputs = CudaMemoryProfilePair.read(RESULTS.resolveSibling("cuda-memory-baseline-repeated.csv"),
                RESULTS.resolveSibling("cuda-memory-optimized.csv"));
        var recomputed = new CudaMemoryComparisonService(ProjectPaths.discover()).compare(inputs);
        require(archive.equals(recomputed), "app calculations match the published archive");
        var slower = recomputed.stream().filter(row -> row.metric() == CudaMemoryComparison.Metric.DOWNLOAD
                && row.workload().simulation().computers() == 129 && row.workload().simulation().steps() == 0)
                .findFirst().orElseThrow();
        require(slower.savedMilliseconds() < 0 && slower.acceleration().orElseThrow() < 1
                && slower.reductionPercent().orElseThrow() < 0, "regressions retain negative timing changes");
        var zero = recomputed.stream().filter(row -> row.metric() == CudaMemoryComparison.Metric.PROPAGATION
                && row.workload().simulation().steps() == 0).findFirst().orElseThrow();
        require(zero.savedMilliseconds() == 0 && zero.acceleration().isEmpty() && zero.reductionPercent().isEmpty(),
                "zero propagation ratio and reduction are unavailable");
    }

    private static void rejected(Path fixture, List<String> lines, String expected) throws Exception {
        Files.write(fixture, lines);
        try {
            CudaMemoryComparisonCsv.read(fixture);
        } catch (IOException failure) {
            require(failure.getMessage().contains(expected), "Incorrect rejection: " + failure);
            return;
        }
        throw new AssertionError("Accepted an invalid memory comparison CSV.");
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
