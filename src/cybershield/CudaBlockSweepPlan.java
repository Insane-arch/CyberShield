package cybershield;

import java.util.List;

record CudaBlockSweepPlan(List<CudaSimulationConfig> workloads, int warmups, int trials) {
    CudaBlockSweepPlan {
        workloads = List.copyOf(workloads);
        if (workloads.isEmpty()) {
            throw new IllegalArgumentException("The sweep requires at least one workload.");
        }
        CudaBenchmarkConfig.validateRunCounts(warmups, trials);
    }

    static CudaBlockSweepPlan create(CudaBlockSweepConfig configuration) {
        return new CudaBlockSweepPlan(configuration.workloads(), configuration.warmups(), configuration.trials());
    }

    int measuredExecutions() {
        return Math.multiplyExact(workloads.size(), trials);
    }

    int totalExecutions() {
        return Math.multiplyExact(workloads.size(), warmups + trials);
    }
}
