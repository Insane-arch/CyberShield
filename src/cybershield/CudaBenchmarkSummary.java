package cybershield;

import java.util.Objects;

/** Aggregate statistics from a verified repeated CUDA workload. */
record CudaBenchmarkSummary(int configurationId, CudaSimulationConfig workload, int warmups, int trials,
                            Statistics cpu, Statistics gpuSpread, Statistics gpuTotal, Statistics trialSpeedup,
                            double medianBasedSpeedup, Winner winner) {
    enum Winner { CPU, GPU, TIE }

    enum Metric {
        CPU("CPU time (ms)"), GPU_SPREAD("GPU propagation (ms)"),
        GPU_TOTAL("GPU total (ms)"), SPEEDUP("Trial speedup (×)");

        private final String label;

        Metric(String label) {
            this.label = label;
        }

        @Override public String toString() {
            return label;
        }
    }

    record Statistics(double minimum, double maximum, double mean, double median, double standardDeviation) {
        Statistics {
            for (double value : new double[]{minimum, maximum, mean, median, standardDeviation}) {
                requireMeasurement(value);
            }
            // The script averages up to 100 double-precision samples before exporting.
            double minimumRounding = 128 * Math.ulp(minimum);
            double maximumRounding = 128 * Math.ulp(maximum);
            if (minimum > maximum || mean < minimum - minimumRounding || mean > maximum + maximumRounding
                    || median < minimum || median > maximum) {
                throw new IllegalArgumentException("Benchmark statistics disagree with minimum and maximum.");
            }
        }
    }

    CudaBenchmarkSummary {
        if (configurationId < 1) {
            throw new IllegalArgumentException("Benchmark configuration ID must be positive.");
        }
        if (workload.steps() != CudaSimulationConfig.recommendedSteps(workload.computers())) {
            throw new IllegalArgumentException("Benchmark steps must match the full propagation budget.");
        }
        CudaBenchmarkConfig.validateRunCounts(warmups, trials);
        Objects.requireNonNull(cpu);
        Objects.requireNonNull(gpuSpread);
        Objects.requireNonNull(gpuTotal);
        Objects.requireNonNull(trialSpeedup);
        requireMeasurement(medianBasedSpeedup);
        Winner expected = medianBasedSpeedup < 1 ? Winner.CPU
                : medianBasedSpeedup > 1 ? Winner.GPU : Winner.TIE;
        if (winner != expected) {
            throw new IllegalArgumentException("Benchmark winner differs from the median-based speedup.");
        }
    }

    Statistics statistics(Metric metric) {
        return switch (metric) {
            case CPU -> cpu;
            case GPU_SPREAD -> gpuSpread;
            case GPU_TOTAL -> gpuTotal;
            case SPEEDUP -> trialSpeedup;
        };
    }

    private static void requireMeasurement(double value) {
        if (!Double.isFinite(value) || value < 0) {
            throw new IllegalArgumentException("Benchmark measurements must be finite and nonnegative.");
        }
    }
}
