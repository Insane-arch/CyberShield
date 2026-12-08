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

    List<CudaSimulationResult> run(CudaBlockSweepPlan plan) throws IOException, InterruptedException {
        var measured = new ArrayList<CudaSimulationResult>(plan.measuredExecutions());
        for (var workload : plan.workloads()) {
            for (int warmup = 0; warmup < plan.warmups(); warmup++) {
                simulation.run(workload);
            }
            for (int trial = 0; trial < plan.trials(); trial++) {
                measured.add(simulation.run(workload));
            }
        }
        return List.copyOf(measured);
    }
}
