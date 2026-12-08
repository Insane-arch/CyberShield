package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;

final class CpuScenarioBatch {
    private CpuScenarioBatch() {}

    static void runThreaded(ScenarioTask[] tasks, int workers) throws InterruptedException {
        tasks = tasks.clone();
        if (workers < 1 || workers > tasks.length) {
            throw new IllegalArgumentException("Workers must be between 1 and the number of scenarios.");
        }
        for (var task : tasks) {
            if (task == null) {
                throw new IllegalArgumentException("The scenario batch contains an empty task.");
            }
        }

        List<Callable<Void>> jobs = new ArrayList<>(workers);
        for (int worker = 0; worker < workers; worker++) {
            var assigned = new ScenarioWorker(tasks, worker, workers);
            jobs.add(() -> {
                assigned.run();
                return null;
            });
        }

        try (var pool = Executors.newFixedThreadPool(workers)) {
            var completed = pool.invokeAll(jobs);
            for (int index = 0; index < completed.size(); index++) {
                try {
                    completed.get(index).get();
                } catch (ExecutionException failure) {
                    throw new IllegalStateException("Scenario worker " + index + " failed.", failure.getCause());
                }
            }
        }
    }
}
