package cybershield;

import java.util.EnumMap;
import java.util.List;
import java.util.OptionalDouble;
import java.util.Objects;

record CpuBenchmarkResult(CpuBenchmarkPlan plan, List<CpuTimingSeries> series) {
    record Row(CpuTimingSeries series, double medianNanos, OptionalDouble speedup) {
        OptionalDouble efficiencyPercent() {
            return speedup.isEmpty() ? OptionalDouble.empty()
                    : OptionalDouble.of(100 * speedup.getAsDouble() / series.workers());
        }
    }

    List<Row> rows() {
        var baselines = new EnumMap<CpuTimingSeries.Kind, Double>(CpuTimingSeries.Kind.class);
        for (var value : series) {
            if (value.mode().equals(CpuExecutionResult.Mode.SEQUENTIAL.toString()) && value.workers() == 1) {
                if (baselines.putIfAbsent(value.kind(), median(value)) != null) {
                    throw new IllegalStateException("Multiple sequential baselines for " + value.kind() + ".");
                }
            }
        }
        return series.stream().map(value -> {
            double typical = median(value);
            Double baseline = baselines.get(value.kind());
            if (baseline == null) {
                throw new IllegalStateException("Missing sequential baseline for " + value.kind() + ".");
            }
            var speedup = typical == 0 || baseline == 0 ? OptionalDouble.empty()
                    : OptionalDouble.of(baseline / typical);
            return new Row(value, typical, speedup);
        }).toList();
    }

    private static double median(CpuTimingSeries value) {
        long[] samples = value.elapsedNanos().stream().mapToLong(Long::longValue).sorted().toArray();
        int middle = samples.length / 2;
        return samples.length % 2 == 0 ? samples[middle - 1] / 2.0 + samples[middle] / 2.0 : samples[middle];
    }

    CpuBenchmarkResult {
        Objects.requireNonNull(plan);
        series = List.copyOf(series);
        if (series.isEmpty() || series.stream().anyMatch(value -> value.elapsedNanos().size() != plan.repetitions().trials())) {
            throw new IllegalArgumentException("The benchmark result must contain all planned measured samples.");
        }
    }
}
