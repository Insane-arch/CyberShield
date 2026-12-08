package cybershield;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class ComparisonCudaService {
    private static final List<CudaSimulationResult.Scenario> SCENARIOS = List.of(
            CudaSimulationResult.Scenario.NO_DEFENCE, CudaSimulationResult.Scenario.ISOLATE_SOURCE,
            CudaSimulationResult.Scenario.PROTECT_MIDDLE);
    private final CudaSimulationService cuda;

    ComparisonCudaService(ProjectPaths paths) {
        cuda = new CudaSimulationService(paths);
    }

    ComparisonResult run(ComparisonWorkload workload, int blockSize) throws IOException, InterruptedException {
        ComparisonMode.CUDA_GPU.requireCompatible(workload);
        var config = new CudaSimulationConfig(workload.computers(), workload.steps(), blockSize);
        var requested = workload.scenarios(1);
        var tasks = new ArrayList<ComparisonResult.Task>();
        double compute = 0;
        double total = 0;
        for (int repetition = 0; repetition < workload.repetitions(); repetition++) {
            var result = cuda.run(config);
            for (var scenario : SCENARIOS) {
                int index = scenario.ordinal();
                var row = result.scenarios().get(index);
                if (row.scenario() != scenario || !row.statesMatch() || !row.expectedStatesMatch()) {
                    throw new IOException("CUDA state verification failed for " + scenario + ".");
                }
                var timing = result.scenarioTimings().get(index);
                tasks.add(new ComparisonResult.Task(requested.get(tasks.size()).defence(), row.gpuCompromised(), List.of()));
                compute += timing.gpuPropagationMilliseconds();
                total += timing.gpuTotalMilliseconds();
            }
        }
        return new ComparisonResult(ComparisonMode.CUDA_GPU, workload, tasks,
                Map.of(ComparisonTiming.COMPUTE, ComparisonTiming.fromMilliseconds(compute),
                        ComparisonTiming.GPU_TOTAL, ComparisonTiming.fromMilliseconds(total)), 1, true);
    }
}
