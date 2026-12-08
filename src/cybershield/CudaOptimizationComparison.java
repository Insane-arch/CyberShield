package cybershield;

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
    }

    private static void requireNonnegative(double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("Benchmark measurements must be finite and nonnegative.");
        }
    }
}
