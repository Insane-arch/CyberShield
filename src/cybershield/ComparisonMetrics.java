package cybershield;

import java.time.Duration;
import java.util.OptionalDouble;

record ComparisonMetrics(OptionalDouble speedup, OptionalDouble efficiency) {
    static java.util.List<ComparisonMode> fastest(ComparisonRun run, ComparisonTiming scope) {
        Duration best = null;
        int measured = 0;
        var modes = new java.util.ArrayList<ComparisonMode>();
        for (var row : run.rows()) {
            if (!row.verified()) {
                continue;
            }
            Duration time = row.result().timings().get(scope);
            if (time == null || time.isZero()) {
                continue;
            }
            measured++;
            if (best == null || time.compareTo(best) < 0) {
                best = time;
                modes.clear();
            }
            if (time.equals(best)) {
                modes.add(row.mode());
            }
        }
        return measured < 2 ? java.util.List.of() : java.util.List.copyOf(modes);
    }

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
