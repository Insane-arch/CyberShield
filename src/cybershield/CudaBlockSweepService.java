package cybershield;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Executes block-size workloads sequentially to keep their GPU measurements independent. */
final class CudaBlockSweepService {
    @FunctionalInterface
    interface SimulationRunner {
        CudaSimulationResult run(CudaSimulationConfig workload) throws IOException, InterruptedException;
    }

    private final SimulationRunner simulation;

    CudaBlockSweepService(ProjectPaths paths) {
        this(new CudaSimulationService(paths)::run);
    }

    CudaBlockSweepService(SimulationRunner simulation) {
        this.simulation = simulation;
    }

    List<CudaBenchmarkTrial> run(CudaBlockSweepPlan plan) throws IOException, InterruptedException {
        var measured = new ArrayList<CudaBenchmarkTrial>(plan.measuredExecutions());
        int configurationId = 0;
        for (var workload : plan.workloads()) {
            configurationId++;
            for (int warmup = 1; warmup <= plan.warmups(); warmup++) {
                runOne(workload, "warm-up", warmup);
            }
            for (int trial = 1; trial <= plan.trials(); trial++) {
                var timing = runOne(workload, "trial", trial).combinedTiming();
                if (timing.speedup().isEmpty()) {
                    throw trialFailure(workload, "trial", trial, new IOException("Native output omitted measured speedup."));
                }
                measured.add(new CudaBenchmarkTrial(configurationId, workload, trial,
                        timing.cpuMilliseconds(), timing.gpuPropagationMilliseconds(),
                        timing.gpuTotalMilliseconds(), timing.speedup().getAsDouble()));
            }
        }
        return List.copyOf(measured);
    }

    private CudaSimulationResult runOne(CudaSimulationConfig workload, String phase, int number)
            throws IOException, InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Block-size benchmark interrupted.");
        }
        try {
            return simulation.run(workload);
        } catch (IOException | IllegalArgumentException failure) {
            throw trialFailure(workload, phase, number, failure);
        }
    }

    private static IOException trialFailure(CudaSimulationConfig workload, String phase, int number,
                                            Exception failure) {
        return new IOException("Block-size benchmark failed during " + phase + " " + number + " for "
                + workload.computers() + " computers at " + workload.blockSize() + " threads per block. "
                + CudaFailureFeedback.summary(failure), failure);
    }
}
