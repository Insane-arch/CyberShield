package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ForkJoinPool;

final class CpuScenarioBatch {
    private CpuScenarioBatch() {}

    static void runThreaded(ScenarioTask[] tasks, int workers) throws InterruptedException {
        tasks = validated(tasks, workers);
        List<Callable<Void>> jobs = new ArrayList<>(workers);
        for (int worker = 0; worker < workers; worker++) {
            var assigned = new ScenarioWorker(tasks, worker, workers);
            jobs.add(() -> {
                assigned.run();
                return null;
            });
        }

        try (var pool = Executors.newFixedThreadPool(workers)) {
            await(pool.invokeAll(jobs));
        }
    }

    static void runProducerConsumer(ScenarioTask[] tasks, int workers, int capacity) throws InterruptedException {
        tasks = validated(tasks, workers);
        var queue = new BlockingTaskQueue(capacity);
        try (var pool = Executors.newFixedThreadPool(workers)) {
            var consumers = new ArrayList<Future<?>>(workers);
            for (int index = 0; index < workers; index++) {
                consumers.add(pool.submit(() -> {
                    try {
                        new ConsumerWorker(queue).run();
                    } catch (RuntimeException | Error failure) {
                        queue.close();
                        throw failure;
                    }
                }));
            }
            IllegalStateException closure = null;
            try {
                for (var task : tasks) {
                    queue.put(task);
                }
            } catch (IllegalStateException failure) {
                closure = failure;
            } catch (InterruptedException failure) {
                pool.shutdownNow();
                throw failure;
            } finally {
                queue.close();
            }
            await(consumers);
            if (closure != null) {
                throw closure;
            }
        }
    }

    static void runQueued(ScenarioTask[] tasks, int workers) throws InterruptedException {
        tasks = validated(tasks, workers);
        var queue = new TaskQueue(tasks);
        List<Callable<Void>> jobs = new ArrayList<>(workers);
        for (int index = 0; index < workers; index++) {
            jobs.add(() -> {
                new QueueWorker(queue).run();
                return null;
            });
        }
        try (var pool = Executors.newFixedThreadPool(workers)) {
            await(pool.invokeAll(jobs));
        }
    }

    static void runForkJoin(ScenarioTask[] tasks, int workers, int threshold) throws InterruptedException {
        tasks = validated(tasks, workers);
        var batch = new SimulationBatchTask(tasks, 0, tasks.length, threshold);
        try (var pool = new ForkJoinPool(workers)) {
            try {
                pool.submit(batch).get();
            } catch (InterruptedException failure) {
                batch.cancel(true);
                pool.shutdownNow();
                throw failure;
            } catch (ExecutionException failure) {
                throw new IllegalStateException("Fork/Join scenario batch failed.", failure.getCause());
            }
        }
    }

    private static ScenarioTask[] validated(ScenarioTask[] tasks, int workers) {
        tasks = tasks.clone();
        if (workers < 1 || workers > tasks.length) {
            throw new IllegalArgumentException("Workers must be between 1 and the number of scenarios.");
        }
        for (var task : tasks) {
            if (task == null) {
                throw new IllegalArgumentException("The scenario batch contains an empty task.");
            }
        }

        return tasks;
    }

    private static void await(List<? extends Future<?>> completed) throws InterruptedException {
        for (int index = 0; index < completed.size(); index++) {
            try {
                completed.get(index).get();
            } catch (ExecutionException failure) {
                throw new IllegalStateException("Scenario worker " + index + " failed.", failure.getCause());
            }
        }
    }
}
