package cybershield;

import java.util.List;

public final class CudaBlockSweepChecks {
    private CudaBlockSweepChecks() {}

    public static void main(String[] args) throws Exception {
        checkBoundaries();
        System.out.println("CUDA block-size sweep checks passed.");
    }

    private static void checkBoundaries() {
        var config = new CudaBlockSweepConfig(List.of(3, 10000), List.of(32, 1024), 20, 100);
        var plan = new CudaBlockSweepPlan(config.workloads(), config.warmups(), config.trials());
        require(plan.workloads().get(0).steps() == 2 && plan.workloads().get(3).steps() == 9999,
                "full propagation budgets at minimum and maximum computer counts");
        require(plan.workloads().get(3).gpuBlocks() == 10 && plan.workloads().get(3).unusedThreads() == 240,
                "launch geometry at largest supported chain");
        require(plan.measuredExecutions() == 400 && plan.totalExecutions() == 480, "maximum repetitions");
        rejects(() -> new CudaBlockSweepConfig(List.of(), List.of(32), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3, 3), List.of(32), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(2), List.of(32), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(10001), List.of(32), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(48), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(32), -1, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(32), 21, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(32), 0, 0));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(32), 0, 101));
    }

    private static void rejects(Runnable work) {
        try {
            work.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted invalid block-size sweep configuration.");
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
