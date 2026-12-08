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

    static CudaBlockSweepPlan create(CudaBlockSweepConfig configuration, CudaDeviceInfo device) {
        var supported = CudaBlockHardware.supportedBlockSizes(device);
        for (int blockSize : configuration.blockSizes()) {
            if (!supported.contains(blockSize)) {
                throw new IllegalArgumentException(device.name() + " does not support a block size of " + blockSize + ".");
            }
        }
        var workloads = configuration.workloads();
        for (var workload : workloads) {
            if (!workload.isCompatibleWith(device)) {
                throw new IllegalArgumentException("The " + workload.computers() + "-computer workload exceeds "
                        + device.name() + "'s launch limits for " + workload.blockSize() + " threads per block.");
            }
        }
        return new CudaBlockSweepPlan(workloads, configuration.warmups(), configuration.trials());
    }

    int measuredExecutions() {
        return Math.multiplyExact(workloads.size(), trials);
    }

    int totalExecutions() {
        return Math.multiplyExact(workloads.size(), warmups + trials);
    }
}
