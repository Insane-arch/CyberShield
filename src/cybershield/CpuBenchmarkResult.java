package cybershield;

import java.util.List;
import java.util.Objects;

record CpuBenchmarkResult(CpuBenchmarkPlan plan, List<CpuTimingSeries> series) {
    CpuBenchmarkResult {
        Objects.requireNonNull(plan);
        series = List.copyOf(series);
        if (series.isEmpty() || series.stream().anyMatch(value -> value.elapsedNanos().size() != plan.repetitions().trials())) {
            throw new IllegalArgumentException("The benchmark result must contain all planned measured samples.");
        }
    }
}
