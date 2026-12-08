package cybershield;

import java.time.Duration;
import java.util.OptionalDouble;

record ComparisonMetrics(OptionalDouble speedup, OptionalDouble efficiency) {
    static ComparisonMetrics from(ComparisonResult reference, ComparisonResult candidate,
                                  ComparisonCorrectness correctness, ComparisonTiming scope) {
        Duration baseline = reference.timings().get(scope);
        Duration measured = candidate.timings().get(scope);
        if (!correctness.verified() || !reference.workload().equals(candidate.workload())
                || baseline == null || measured == null || baseline.isZero() || measured.isZero()) {
            return new ComparisonMetrics(OptionalDouble.empty(), OptionalDouble.empty());
        }
        double speedup = (double) baseline.toNanos() / measured.toNanos();
        OptionalDouble efficiency = candidate.mode() == ComparisonMode.CUDA_GPU ? OptionalDouble.empty()
                : OptionalDouble.of(speedup / candidate.parallelism());
        return new ComparisonMetrics(OptionalDouble.of(speedup), efficiency);
    }
}
