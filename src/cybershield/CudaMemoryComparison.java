package cybershield;

import java.util.Arrays;
import java.util.Objects;
import java.util.OptionalDouble;

record CudaMemoryComparison(Workload workload, Metric metric, Timing baseline, Timing optimized) {
    CudaMemoryComparison {
        Objects.requireNonNull(workload);
        Objects.requireNonNull(metric);
        Objects.requireNonNull(baseline);
        Objects.requireNonNull(optimized);
    }

    record Workload(CudaSimulationConfig simulation, int warmups, String architecture, int trials) {
        Workload {
            Objects.requireNonNull(simulation);
            CudaBenchmarkConfig.validateRunCounts(warmups, trials);
            if (architecture == null || !architecture.matches("sm_[0-9]+[a-z]?")) {
                throw new IllegalArgumentException("Invalid CUDA profiling architecture.");
            }
        }
    }

    enum Metric {
        ALLOCATION("AllocationMs", "Allocation"),
        UPLOAD("UploadMs", "Host to device"),
        DOWNLOAD("DownloadMs", "Device to host"),
        RELEASE("ReleaseMs", "Release"),
        PROPAGATION("PropagationMs", "GPU propagation"),
        TOTAL("GpuTotalMs", "GPU total");

        private final String field;
        private final String label;

        Metric(String field, String label) {
            this.field = field;
            this.label = label;
        }

        static Metric fromField(String field) {
            return Arrays.stream(values()).filter(metric -> metric.field.equals(field)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Unknown memory metric " + field + "."));
        }

        @Override public String toString() {
            return label;
        }
    }

    record Timing(double minimum, double median, double maximum, double populationDeviation) {
        Timing {
            if (!Double.isFinite(minimum) || !Double.isFinite(median) || !Double.isFinite(maximum)
                    || !Double.isFinite(populationDeviation) || minimum < 0
                    || median < minimum || median > maximum || populationDeviation < 0) {
                throw new IllegalArgumentException("Invalid benchmark timing statistics.");
            }
        }
    }

    double savedMilliseconds() {
        return baseline.median() - optimized.median();
    }

    OptionalDouble acceleration() {
        double ratio = baseline.median() / optimized.median();
        return Double.isFinite(ratio) ? OptionalDouble.of(ratio) : OptionalDouble.empty();
    }

    OptionalDouble reductionPercent() {
        return baseline.median() == 0 ? OptionalDouble.empty()
                : OptionalDouble.of(100 * savedMilliseconds() / baseline.median());
    }
}
