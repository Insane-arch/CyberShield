package cybershield;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

/** One comparison of equivalent baseline and optimized CUDA benchmark configurations. */
record CudaOptimizationComparison(int configurationId, CudaSimulationConfig workload, int warmups, int trials,
                                  Measurement baseline, Measurement optimized, double gpuSpreadReductionPercent,
                                  double gpuTotalTimeSavedMs, double gpuTotalReductionPercent,
                                  double gpuAccelerationFactor, Status status) {
    enum Status { IMPROVED, REGRESSED, UNCHANGED }

    record Measurement(double cpuMedianMs, double gpuSpreadMedianMs, double gpuTotalMedianMs,
                       double gpuTotalStdDevMs, double medianBasedSpeedup, CudaBenchmarkSummary.Winner winner) {
        Measurement {
            for (double value : new double[]{cpuMedianMs, gpuSpreadMedianMs, gpuTotalMedianMs,
                    gpuTotalStdDevMs, medianBasedSpeedup}) {
                requireNonnegative(value);
            }
            if (gpuSpreadMedianMs > gpuTotalMedianMs) {
                throw new IllegalArgumentException("GPU propagation median exceeds the GPU total median.");
            }
            Objects.requireNonNull(winner);
        }
    }

    CudaOptimizationComparison {
        if (configurationId < 1) {
            throw new IllegalArgumentException("Benchmark configuration ID must be positive.");
        }
        if (workload.steps() != CudaSimulationConfig.recommendedSteps(workload.computers())) {
            throw new IllegalArgumentException("Benchmark steps must match the full propagation budget.");
        }
        CudaBenchmarkConfig.validateRunCounts(warmups, trials);
        Objects.requireNonNull(baseline);
        Objects.requireNonNull(optimized);
        Objects.requireNonNull(status);
        requireNonnegative(gpuAccelerationFactor);
        if (!Double.isFinite(gpuSpreadReductionPercent) || gpuSpreadReductionPercent > 100
                || !Double.isFinite(gpuTotalReductionPercent) || gpuTotalReductionPercent > 100
                || !Double.isFinite(gpuTotalTimeSavedMs)) {
            throw new IllegalArgumentException("Invalid benchmark timing reduction.");
        }
        boolean consistent = switch (status) {
            case IMPROVED -> baseline.gpuTotalMedianMs() >= optimized.gpuTotalMedianMs()
                    && gpuTotalTimeSavedMs >= 0 && gpuTotalReductionPercent >= 0 && gpuAccelerationFactor >= 1;
            case REGRESSED -> baseline.gpuTotalMedianMs() <= optimized.gpuTotalMedianMs()
                    && gpuTotalTimeSavedMs <= 0 && gpuTotalReductionPercent <= 0 && gpuAccelerationFactor <= 1;
            case UNCHANGED -> baseline.gpuTotalMedianMs() == optimized.gpuTotalMedianMs()
                    && gpuTotalTimeSavedMs == 0 && gpuTotalReductionPercent == 0 && gpuAccelerationFactor == 1;
        };
        if (!consistent) {
            throw new IllegalArgumentException("Optimization status disagrees with the reported GPU total change.");
        }
    }

    static List<CudaOptimizationComparison> compareSummaries(List<CudaBenchmarkSummary> baseline,
                                                               List<CudaBenchmarkSummary> optimized) {
        if (baseline.isEmpty() || baseline.size() != optimized.size()) {
            throw new IllegalArgumentException("Both files must contain the same nonempty set of configurations.");
        }
        var optimizedById = new HashMap<Integer, CudaBenchmarkSummary>();
        for (var summary : optimized) {
            if (optimizedById.putIfAbsent(summary.configurationId(), summary) != null) {
                throw new IllegalArgumentException("Duplicate optimized configuration " + summary.configurationId() + ".");
            }
        }

        var results = new ArrayList<CudaOptimizationComparison>();
        for (var first : baseline) {
            var second = optimizedById.remove(first.configurationId());
            if (second == null || !first.workload().equals(second.workload())
                    || first.warmups() != second.warmups() || first.trials() != second.trials()) {
                throw new IllegalArgumentException("Configuration " + first.configurationId()
                        + " differs in the baseline and optimized summaries.");
            }
            results.add(compare(first, second));
        }
        return List.copyOf(results);
    }

    private static CudaOptimizationComparison compare(CudaBenchmarkSummary baseline, CudaBenchmarkSummary optimized) {
        var first = measurement(baseline);
        var second = measurement(optimized);
        if (first.gpuSpreadMedianMs() == 0 || first.gpuTotalMedianMs() == 0 || second.gpuTotalMedianMs() == 0) {
            throw new IllegalArgumentException("GPU timing reductions require positive baseline propagation and total times"
                    + " and a positive optimized total time.");
        }
        double totalSaved = first.gpuTotalMedianMs() - second.gpuTotalMedianMs();
        Status status = totalSaved > 0 ? Status.IMPROVED : totalSaved < 0 ? Status.REGRESSED : Status.UNCHANGED;
        return new CudaOptimizationComparison(baseline.configurationId(), baseline.workload(), baseline.warmups(),
                baseline.trials(), first, second,
                (first.gpuSpreadMedianMs() - second.gpuSpreadMedianMs()) / first.gpuSpreadMedianMs() * 100,
                totalSaved, totalSaved / first.gpuTotalMedianMs() * 100,
                first.gpuTotalMedianMs() / second.gpuTotalMedianMs(), status);
    }

    private static Measurement measurement(CudaBenchmarkSummary summary) {
        return new Measurement(summary.cpu().median(), summary.gpuSpread().median(), summary.gpuTotal().median(),
                summary.gpuTotal().standardDeviation(), summary.medianBasedSpeedup(), summary.winner());
    }

    private static void requireNonnegative(double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("Benchmark measurements must be finite and nonnegative.");
        }
    }
}
