package cybershield;

/** A verified measured trial from a CUDA benchmark export. */
record CudaBenchmarkTrial(int configurationId, CudaSimulationConfig workload, int trialNumber,
                          double cpuMilliseconds, double gpuSpreadMilliseconds, double gpuTotalMilliseconds,
                          double speedup) {
    CudaBenchmarkTrial {
        if (configurationId < 1) {
            throw new IllegalArgumentException("Benchmark configuration ID must be positive.");
        }
        if (workload.steps() != CudaSimulationConfig.recommendedSteps(workload.computers())) {
            throw new IllegalArgumentException("Benchmark steps must match the full propagation budget.");
        }
        if (trialNumber < 1 || trialNumber > CudaBenchmarkConfig.MAX_TRIALS) {
            throw new IllegalArgumentException("Invalid measured trial number.");
        }
        requireMeasurement(cpuMilliseconds);
        requireMeasurement(gpuSpreadMilliseconds);
        requireMeasurement(gpuTotalMilliseconds);
        requireMeasurement(speedup);
        if (gpuSpreadMilliseconds > gpuTotalMilliseconds) {
            throw new IllegalArgumentException("GPU propagation time exceeds the total GPU time.");
        }
    }

    private static void requireMeasurement(double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("Benchmark measurements must be finite and nonnegative.");
        }
    }
}
