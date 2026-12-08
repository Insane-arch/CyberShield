package cybershield;

import java.io.IOException;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Executes block-size workloads sequentially to keep their GPU measurements independent. */
final class CudaBlockSweepService {
    @FunctionalInterface
    interface SimulationRunner {
        CudaSimulationResult run(CudaSimulationConfig workload) throws IOException, InterruptedException;
    }

    record Progress(int completed, int total, CudaSimulationConfig workload, String phase, int number) {}

    private final SimulationRunner simulation;

    CudaBlockSweepService(ProjectPaths paths) {
        this(new CudaSimulationService(paths)::run);
    }

    CudaBlockSweepService(SimulationRunner simulation) {
        this.simulation = simulation;
    }

    CudaBlockSweepResult run(CudaBlockSweepPlan plan) throws IOException, InterruptedException {
        return run(plan, ignored -> {});
    }

    CudaBlockSweepResult run(CudaBlockSweepPlan plan, Consumer<Progress> progress)
            throws IOException, InterruptedException {
        var measured = new ArrayList<CudaBenchmarkTrial>(plan.measuredExecutions());
        int configurationId = 0;
        int complete = 0;
        int total = plan.totalExecutions();
        var referenceStates = new HashMap<Integer, Map<CudaSimulationResult.Scenario, CudaSimulationResult.ScenarioResult>>();
        for (var workload : plan.workloads()) {
            configurationId++;
            for (int warmup = 1; warmup <= plan.warmups(); warmup++) {
                runOne(workload, "warm-up", warmup, referenceStates);
                progress.accept(new Progress(++complete, total, workload, "warm-up", warmup));
            }
            for (int trial = 1; trial <= plan.trials(); trial++) {
                var timing = runOne(workload, "trial", trial, referenceStates).combinedTiming();
                if (timing.speedup().isEmpty()) {
                    throw trialFailure(workload, "trial", trial, new IOException("Native output omitted measured speedup."));
                }
                measured.add(new CudaBenchmarkTrial(configurationId, workload, trial,
                        timing.cpuMilliseconds(), timing.gpuPropagationMilliseconds(),
                        timing.gpuTotalMilliseconds(), timing.speedup().getAsDouble()));
                progress.accept(new Progress(++complete, total, workload, "trial", trial));
            }
        }
        return new CudaBlockSweepResult(plan, measured);
    }

    private CudaSimulationResult runOne(CudaSimulationConfig workload, String phase, int number,
            Map<Integer, Map<CudaSimulationResult.Scenario, CudaSimulationResult.ScenarioResult>> referenceStates)
            throws IOException, InterruptedException {
        if (Thread.currentThread().isInterrupted()) {
            throw new InterruptedException("Block-size benchmark interrupted.");
        }
        try {
            var result = simulation.run(workload);
            if (!result.configuration().equals(workload)) {
                throw new IOException("Native configuration differs from the planned workload.");
            }
            var states = new EnumMap<CudaSimulationResult.Scenario, CudaSimulationResult.ScenarioResult>(
                    CudaSimulationResult.Scenario.class);
            for (var scenario : result.scenarios()) {
                if (!scenario.statesMatch() || !scenario.expectedStatesMatch()
                        || scenario.cpuCompromised() != scenario.gpuCompromised()
                        || states.putIfAbsent(scenario.scenario(), scenario) != null) {
                    throw new IOException("Native containment outcomes did not verify.");
                }
            }
            if (states.size() != CudaSimulationResult.Scenario.values().length) {
                throw new IOException("Native containment outcomes are incomplete.");
            }
            var expected = referenceStates.putIfAbsent(workload.computers(), states);
            if (expected != null && !expected.equals(states)) {
                throw new IOException("Containment outcomes differ across block sizes or repeat runs.");
            }
            return result;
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
