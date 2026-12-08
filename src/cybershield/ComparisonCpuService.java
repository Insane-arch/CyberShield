package cybershield;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Map;

final class ComparisonCpuService {
    private final CpuBatchExecutionService batches = new CpuBatchExecutionService();

    ComparisonResult sequential(ComparisonWorkload workload) throws InterruptedException {
        return runBatch(workload, ComparisonMode.SEQUENTIAL_CPU, CpuBatchExecutionService.Schedule.SEQUENTIAL, 1);
    }

    ComparisonResult multithreaded(ComparisonWorkload workload, int workers) throws InterruptedException {
        return runBatch(workload, ComparisonMode.MULTITHREADED_CPU, CpuBatchExecutionService.Schedule.STATIC,
                Math.min(workers, workload.tasks()));
    }

    ComparisonResult dataParallel(ComparisonWorkload workload, int workers) throws InterruptedException {
        return runSteps(workload, ComparisonMode.DATA_PARALLEL_CPU, CpuExecutionResult.Mode.PER_STEP, workers);
    }

    ComparisonResult threadPool(ComparisonWorkload workload, int workers) throws InterruptedException {
        return runSteps(workload, ComparisonMode.THREAD_POOL_CPU, CpuExecutionResult.Mode.POOLED, workers);
    }

    private ComparisonResult runSteps(ComparisonWorkload workload, ComparisonMode mode,
                                      CpuExecutionResult.Mode engine, int workers) throws InterruptedException {
        var steps = new CpuExecutionService();
        var tasks = new ArrayList<ComparisonResult.Task>();
        long elapsed = 0;
        for (var scenario : workload.scenarios(workers)) {
            var result = steps.run(scenario, engine);
            elapsed += result.elapsedNanos();
            tasks.add(new ComparisonResult.Task(scenario.defence(), result.compromisedCount(), result.states()));
        }
        return new ComparisonResult(mode, workload, tasks,
                Map.of(ComparisonTiming.COMPUTE, Duration.ofNanos(elapsed)), workers, false);
    }

    private ComparisonResult runBatch(ComparisonWorkload workload, ComparisonMode mode,
                                      CpuBatchExecutionService.Schedule schedule, int workers)
            throws InterruptedException {
        var result = batches.run(workload.scenarios(1), schedule, workers);
        var tasks = result.scenarios().stream()
                .map(task -> new ComparisonResult.Task(task.workload().defence(), task.compromised(), task.states()))
                .toList();
        return new ComparisonResult(mode, workload, tasks,
                Map.of(ComparisonTiming.COMPUTE, Duration.ofNanos(result.elapsedNanos())), result.workers(), false);
    }
}
