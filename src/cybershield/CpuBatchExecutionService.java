package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.util.Comparator;
import java.util.stream.IntStream;

final class CpuBatchExecutionService {
    enum Schedule {
        SEQUENTIAL("Sequential"), STATIC("Static workers"), DYNAMIC("Dynamic queue"),
        PRODUCER_CONSUMER("Producer-consumer"), FORK_JOIN("Fork/Join");

        private final String label;

        Schedule(String label) {
            this.label = label;
        }

        @Override public String toString() {
            return label;
        }
    }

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

        var scheduled = schedule == Schedule.DYNAMIC ? admissionOrder(workloads).stream()
                .map(index -> tasks[index]).toArray(ScenarioTask[]::new) : tasks;
        long start = System.nanoTime();
        execute(schedule, scheduled, workers);
        long elapsed = System.nanoTime() - start;

        var results = new ArrayList<ScenarioResult>(tasks.length);
        for (int index = 0; index < tasks.length; index++) {
            results.add(new ScenarioResult(workloads.get(index), tasks[index].getCompromisedCount(),
                    CpuExecutionService.snapshot(networks[index])));
        }
        return new Result(schedule, workers, elapsed, results);
    }

    static List<Integer> admissionOrder(List<CpuWorkload> workloads) {
        return IntStream.range(0, workloads.size()).boxed()
                .sorted(Comparator.comparingLong((Integer index) -> estimatedWork(workloads.get(index))).reversed())
                .toList();
    }

    private static long estimatedWork(CpuWorkload workload) {
        // The current CPU implementation scans potential neighbours within each simulation step.
        return (long) workload.computers() * workload.computers() * workload.steps();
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
