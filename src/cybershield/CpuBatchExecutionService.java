package cybershield;

import java.util.ArrayList;
import java.util.List;

final class CpuBatchExecutionService {
    enum Schedule { SEQUENTIAL, STATIC, DYNAMIC, PRODUCER_CONSUMER, FORK_JOIN }

    record ScenarioResult(CpuWorkload workload, int compromised, List<CpuExecutionResult.NodeState> states) {
        ScenarioResult {
            states = List.copyOf(states);
        }
    }

    record Result(Schedule schedule, int workers, long elapsedNanos, List<ScenarioResult> scenarios) {
        Result {
            scenarios = List.copyOf(scenarios);
        }
    }

    Result run(List<CpuWorkload> workloads, Schedule schedule, int requestedWorkers) throws InterruptedException {
        workloads = List.copyOf(workloads);
        if (workloads.isEmpty()) {
            throw new IllegalArgumentException("Select at least one scenario.");
        }
        int workers = schedule == Schedule.SEQUENTIAL ? 1 : requestedWorkers;
        int maxWorkers = CpuWorkload.maximumWorkers(workloads.size());
        if (workers < 1 || workers > maxWorkers) {
            throw new IllegalArgumentException("Scenario workers must be between 1 and " + maxWorkers + ".");
        }
        var networks = new Network[workloads.size()];
        var tasks = new ScenarioTask[workloads.size()];
        for (int index = 0; index < workloads.size(); index++) {
            var workload = workloads.get(index);
            networks[index] = workload.createNetwork();
            tasks[index] = new ScenarioTask(networks[index], workload.steps());
        }

        long start = System.nanoTime();
        execute(schedule, tasks, workers);
        long elapsed = System.nanoTime() - start;

        var results = new ArrayList<ScenarioResult>(tasks.length);
        for (int index = 0; index < tasks.length; index++) {
            results.add(new ScenarioResult(workloads.get(index), tasks[index].getCompromisedCount(),
                    CpuExecutionService.snapshot(networks[index])));
        }
        return new Result(schedule, workers, elapsed, results);
    }

    private static void execute(Schedule schedule, ScenarioTask[] tasks, int workers) throws InterruptedException {
        switch (schedule) {
            case SEQUENTIAL -> {
                for (var task : tasks) {
                    if (Thread.currentThread().isInterrupted()) {
                        throw new InterruptedException("Scenario batch interrupted.");
                    }
                    task.run();
                }
            }
            case STATIC -> CpuScenarioBatch.runThreaded(tasks, workers);
            case DYNAMIC -> CpuScenarioBatch.runQueued(tasks, workers);
            case PRODUCER_CONSUMER -> CpuScenarioBatch.runProducerConsumer(tasks, workers, workers);
            case FORK_JOIN -> CpuScenarioBatch.runForkJoin(tasks, workers, Math.max(1, tasks.length / (workers * 2)));
        }
    }
}
