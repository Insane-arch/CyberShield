package cybershield;

import java.util.List;

public final class ComparisonChecks {
    private ComparisonChecks() {}

    public static void main(String[] args) throws Exception {
        workloads();
        System.out.println("Comparison checks passed.");
    }

    private static void workloads() throws Exception {
        var chain = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 100, 99, 4);
        var shortChain = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 100, 20, 4);
        var ring = new ComparisonWorkload(CpuWorkload.Topology.RING, 100, 99, 4);
        var shortBatch = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 100, 99, 1);
        require(chain.tasks() == 12 && chain.scenarios(3).get(11).defence() == CpuWorkload.Defence.PROTECT, "Ordered twelve-task workload");
        for (var mode : ComparisonMode.values()) {
            require(mode.incompatibility(chain).isEmpty(), "Common four-repetition chain supports " + mode);
        }
        require(ComparisonMode.CUDA_GPU.incompatibility(ring).isPresent(), "CUDA requires chain topology");
        require(ComparisonMode.MPI_RANKS.incompatibility(shortBatch).isPresent(), "MPI requires four repetitions");
        require(ComparisonMode.TCP_WORKERS.incompatibility(shortChain).isPresent(), "TCP requires the fixed step count");
        require(ComparisonMode.TCP_WORKERS.incompatibility(shortBatch).isEmpty(), "TCP supports one scenario group");
        var cpu = new ComparisonCpuService();
        var reference = cpu.sequential(chain);
        for (var other : List.of(shortChain, ring, shortBatch)) {
            try {
                ComparisonCorrectness.verify(reference, cpu.sequential(other));
                throw new AssertionError("Different workloads must not compare.");
            } catch (IllegalArgumentException expected) {
                require(expected.getMessage().contains("identical"), "Incompatible comparison diagnostic");
            }
        }
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name);
        }
    }
}
