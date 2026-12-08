package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Compares the same independent workloads in the sequential simulator and on TCP workers. */
public final class SocketBatchBenchmark {
    public record Configuration(DistributedBatch.Request request, DistributedBatch.Scheduling scheduling,
            int warmups, int trials) {
        public Configuration {
            Objects.requireNonNull(request, "request");
            Objects.requireNonNull(scheduling, "scheduling");
            if (request.tasks().isEmpty() || warmups < 0 || trials < 1) {
                throw new IllegalArgumentException("Supply at least one task, non-negative warmups, and positive trials.");
            }
        }
    }

    public record Trial(boolean sequentialFirst, long sequentialNanos, long distributedNanos,
            DistributedBatch.Report distributedReport) {
    }

    public record Report(Configuration configuration, List<Trial> trials) {
        public Report {
            trials = List.copyOf(trials);
        }
    }

    private record SequentialRun(List<Integer> totals, long elapsedNanos) {
    }

    private record DistributedRun(DistributedBatch.Report report, long elapsedNanos) {
    }

    private SocketBatchBenchmark() {
    }

    public static Report run(Configuration configuration) throws InterruptedException {
        for (int run = 0; run < configuration.warmups(); run++) {
            trial(configuration, run % 2 == 0);
        }
        List<Trial> trials = new ArrayList<>();
        for (int run = 0; run < configuration.trials(); run++) {
            trials.add(trial(configuration, run % 2 == 0));
        }
        return new Report(configuration, trials);
    }

    private static Trial trial(Configuration configuration, boolean sequentialFirst) throws InterruptedException {
        SequentialRun sequential;
        DistributedRun distributed;
        if (sequentialFirst) {
            sequential = sequential(configuration.request().tasks());
            distributed = distributed(configuration);
        } else {
            distributed = distributed(configuration);
            sequential = sequential(configuration.request().tasks());
        }
        List<DistributedBatch.Result> results = distributed.report().results();
        for (int index = 0; index < results.size(); index++) {
            DistributedBatch.Result result = results.get(index);
            if (result.status() != DistributedBatch.Status.COMPLETED
                    || !sequential.totals().get(index).equals(result.compromisedCount())) {
                throw new IllegalStateException("Distributed benchmark verification failed for task "
                        + result.taskId() + ": expected " + sequential.totals().get(index) + ", result " + result);
            }
        }
        return new Trial(sequentialFirst, sequential.elapsedNanos(), distributed.elapsedNanos(), distributed.report());
    }

    private static SequentialRun sequential(List<DistributedBatch.Task> tasks) throws InterruptedException {
        long start = System.nanoTime();
        List<Integer> totals = new ArrayList<>(tasks.size());
        for (DistributedBatch.Task task : tasks) {
            if (Thread.interrupted()) {
                throw new InterruptedException("Sequential benchmark interrupted.");
            }
            totals.add(task.sequentialTotal());
        }
        return new SequentialRun(totals, System.nanoTime() - start);
    }

    private static DistributedRun distributed(Configuration configuration) throws InterruptedException {
        long start = System.nanoTime();
        var report = DistributedBatch.run(configuration.request(), configuration.scheduling(), result -> {});
        return new DistributedRun(report, System.nanoTime() - start);
    }
}
