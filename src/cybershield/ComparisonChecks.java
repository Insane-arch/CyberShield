package cybershield;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ComparisonChecks {
    private ComparisonChecks() {}

    public static void main(String[] args) throws Exception {
        workloads();
        metrics();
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

    private static void metrics() throws InterruptedException {
        var workload = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 3, 2, 1);
        var source = new ComparisonCpuService().sequential(workload);
        var scope = ComparisonTiming.COMPUTE;
        var reference = timed(source, ComparisonMode.SEQUENTIAL_CPU, scope, 8, 1);
        var parallel = timed(source, ComparisonMode.THREAD_POOL_CPU, scope, 2, 4);
        var checked = ComparisonCorrectness.verify(reference, parallel);
        var values = ComparisonMetrics.from(reference, parallel, checked, scope);
        require(values.speedup().orElseThrow() == 4.0 && values.efficiency().orElseThrow() == 1.0, "Matched timing ratios");
        require(ComparisonMetrics.from(reference, parallel, checked, ComparisonTiming.PROCESS).speedup().isEmpty(), "Different scope");
        var cuda = timed(source, ComparisonMode.CUDA_GPU, scope, 2, 1);
        require(ComparisonMetrics.from(reference, cuda, checked, scope).efficiency().isEmpty(), "No CUDA efficiency denominator");
        var zero = timed(source, ComparisonMode.DATA_PARALLEL_CPU, scope, 0, 2);
        require(ComparisonMetrics.from(reference, zero, checked, scope).speedup().isEmpty(), "Zero timing");
        var damaged = new ArrayList<>(parallel.tasks());
        var original = damaged.getFirst();
        damaged.set(0, new ComparisonResult.Task(original.defence(), 0, original.finalStates()));
        var corrupt = new ComparisonResult(parallel.mode(), workload, damaged,
                Map.of(scope, Duration.ofNanos(1)), 4, false);
        var mismatch = ComparisonCorrectness.verify(reference, corrupt);
        require(mismatch.mismatchedTasks().equals(List.of(1)), "First compromised count differs");
        require(ComparisonMetrics.from(reference, corrupt, mismatch, scope).speedup().isEmpty(), "Failed correctness bars performance metrics");
        var request = new ComparisonRequest(workload, java.util.Set.of(), 1, 128, null, false, null);
        var rows = List.of(new ComparisonRun.Row(reference.mode(), reference, checked, ""),
                new ComparisonRun.Row(parallel.mode(), parallel, checked, ""),
                new ComparisonRun.Row(cuda.mode(), cuda, checked, ""),
                new ComparisonRun.Row(corrupt.mode(), corrupt, mismatch, ""));
        require(ComparisonMetrics.fastest(new ComparisonRun(request, reference, rows, ""), scope)
                .equals(List.of(ComparisonMode.THREAD_POOL_CPU, ComparisonMode.CUDA_GPU)), "Verified ties preserve both winners");
        require(ComparisonTiming.fromMilliseconds(1.25).equals(Duration.ofNanos(1_250_000)), "Milliseconds to nanoseconds");
    }

    private static ComparisonResult timed(ComparisonResult source, ComparisonMode mode, ComparisonTiming scope,
                                          long nanos, int parallelism) {
        return new ComparisonResult(mode, source.workload(), source.tasks(), Map.of(scope, Duration.ofNanos(nanos)), parallelism, false);
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name);
        }
    }
}
