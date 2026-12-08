package cybershield;

import java.io.IOException;
import java.time.Duration;

record DistributedComparison(DistributedResult result, Duration localCompute) {
    java.util.Map<String, Integer> tasksByExecutor() {
        var counts = new java.util.LinkedHashMap<String, Integer>();
        for (var task : result.tasks()) {
            counts.merge(task.executor(), 1, Integer::sum);
        }
        return java.util.Collections.unmodifiableMap(counts);
    }

    java.util.OptionalDouble speedup() {
        if (localCompute.isZero() || result.elapsed().isZero()) {
            return java.util.OptionalDouble.empty();
        }
        return java.util.OptionalDouble.of((double) localCompute.toNanos() / result.elapsed().toNanos());
    }

    static DistributedComparison verify(DistributedResult result) throws IOException, InterruptedException {
        long elapsed = 0;
        for (var row : result.tasks()) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("Distributed comparison cancelled.");
            }
            var workload = new CpuWorkload(CpuWorkload.Topology.CHAIN, result.computers(), result.steps(), row.defence(), 1);
            var task = new ScenarioTask(workload.createNetwork(), workload.steps());
            long start = System.nanoTime();
            task.run();
            elapsed += System.nanoTime() - start;
            if (!row.matches() || task.getCompromisedCount() != row.remote()) {
                throw new IOException("Local and remote totals differ for task " + row.id() + ".");
            }
        }
        return new DistributedComparison(result, Duration.ofNanos(elapsed));
    }
}
