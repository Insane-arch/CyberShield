package cybershield;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

record CpuBenchmarkPlan(CpuWorkload workload, CpuBenchmarkConfig repetitions) {
    CpuBenchmarkPlan {
        Objects.requireNonNull(workload);
        Objects.requireNonNull(repetitions);
        if (repetitions.workerCounts().stream().anyMatch(count -> count > CpuWorkload.maximumWorkers(workload.computers()))) {
            throw new IllegalArgumentException("A worker selection exceeds the selected network size or supported limit.");
        }
    }

    CpuWorkload baseline() {
        return variant(workload.defence(), 1);
    }

    List<CpuWorkload> stepWorkloads() {
        return repetitions.workerCounts().stream().map(workers -> variant(workload.defence(), workers)).toList();
    }

    List<CpuWorkload> scenarioBatch() {
        return Arrays.stream(CpuWorkload.Defence.values()).map(defence -> variant(defence, 1)).toList();
    }

    private CpuWorkload variant(CpuWorkload.Defence defence, int workers) {
        return new CpuWorkload(workload.topology(), workload.computers(), workload.steps(), defence, workers);
    }
}
