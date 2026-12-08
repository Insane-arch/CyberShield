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
            for (int warmup = 0; warmup < plan.warmups(); warmup++) {
                simulation.run(workload);
            }
            for (int trial = 1; trial <= plan.trials(); trial++) {
                var timing = simulation.run(workload).combinedTiming();
                if (timing.speedup().isEmpty()) {
                    throw new IOException("Simulation did not report measured speedup for block size " + workload.blockSize() + ".");
                }
                measured.add(new CudaBenchmarkTrial(configurationId, workload, trial,
                        timing.cpuMilliseconds(), timing.gpuPropagationMilliseconds(),
                        timing.gpuTotalMilliseconds(), timing.speedup().getAsDouble()));
            }
        }
        return List.copyOf(measured);
    }
}
