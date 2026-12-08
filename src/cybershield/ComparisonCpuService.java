package cybershield;

import java.time.Duration;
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
