package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.stream.Collectors;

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
        public Trial {
            Objects.requireNonNull(distributedReport, "distributedReport");
            if (sequentialNanos < 0 || distributedNanos < 0) {
                throw new IllegalArgumentException("Benchmark durations must be nonnegative.");
            }
        }
    }

    public record Report(Configuration configuration, List<Trial> trials) {
        public Report {
            Objects.requireNonNull(configuration, "configuration");
            trials = List.copyOf(trials);
            if (trials.size() != configuration.trials()) {
                throw new IllegalArgumentException("Expected one result per measured TCP trial.");
            }
        }

        public Summary summarize() {
            Timing sequential = timing(trials.stream().mapToLong(Trial::sequentialNanos).toArray());
            Timing distributed = timing(trials.stream().mapToLong(Trial::distributedNanos).toArray());
            double distributedMean = distributed.meanNanos();
            double speedup = distributedMean > 0 ? sequential.meanNanos() / distributedMean : Double.NaN;
            double efficiency = speedup / configuration.request().endpoints().size();
            double throughput = distributedMean > 0
                    ? configuration.request().tasks().size() * 1_000_000_000.0 / distributedMean : Double.NaN;
            double averageSpread = trials.stream().mapToInt(trial -> trial.distributedReport().completedTaskSpread())
                    .average().orElseThrow();
            return new Summary(sequential, distributed, speedup, efficiency, throughput, averageSpread);
        }

        /** Writes a complete trial CSV and preserves any file already at the destination. */
        public Path exportCsv(Path destination) throws IOException {
            Path target = destination.toAbsolutePath().normalize();
            if (target.getFileName() == null) {
                throw new IllegalArgumentException("The benchmark destination must name a file.");
            }
            Path parent = Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(parent, ".cybershield-benchmark-", ".csv");
            try {
                writeCsv(temporary);
                return Files.move(temporary, target);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }

        private void writeCsv(Path file) throws IOException {
            var request = configuration.request();
            String workload = describeWorkload(request.tasks());
            String ports = describePorts(request.endpoints().stream().map(java.net.InetSocketAddress::getPort).toList());
            int workerCount = request.endpoints().size();
            try (var writer = Files.newBufferedWriter(file)) {
                writer.write("trial,first_mode,scheduling,workers,task_count,workload_computers_steps_scenario,warmups,"
                        + "sequential_ns,distributed_end_to_end_ns,coordinator_ns,worker_task_spread,retry_attempts,"
                        + "recovered_tasks,failed_request_ns_sum,retried_request_ns_sum,connect_ns_sum,"
                        + "request_write_ns_sum,response_read_ns_sum,connection_batch_size,connections_established,"
                        + "worker_protocol,worker_ports");
                writer.newLine();
                for (int index = 0; index < trials.size(); index++) {
                    Trial trial = trials.get(index);
                    var batch = trial.distributedReport();
                    var costs = requestCosts(batch.attempts());
                    writer.write(String.format(Locale.ROOT, "%d,%s,%s,%d,%d,%s,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%d,%s,%s",
                            index + 1, trial.sequentialFirst() ? "sequential" : "distributed",
                            configuration.scheduling(), workerCount, configuration.request().tasks().size(),
                            workload, configuration.warmups(), trial.sequentialNanos(), trial.distributedNanos(),
                            batch.elapsedNanos(), batch.completedTaskSpread(), batch.retryAttempts(),
                            batch.recoveredTasks(), costs.failedNanos(), costs.retriedNanos(), costs.connectNanos(),
                            costs.writeNanos(), costs.readNanos(), configuration.request().options().connectionBatchSize(),
                            batch.establishedConnections(), request.options().protocol(), ports));
                    writer.newLine();
                }
            }
        }
    }

    private record RequestCosts(long failedNanos, long retriedNanos, long connectNanos, long writeNanos,
            long readNanos) {
    }

    public record Timing(long minimumNanos, long maximumNanos, double meanNanos, double medianNanos,
            double populationDeviationNanos) {
    }

    public record Summary(Timing sequential, Timing distributed, double speedup, double efficiency,
            double tasksPerSecond, double averageCompletedTaskSpread) {
    }

    private record SequentialRun(List<Integer> totals, long elapsedNanos) {
    }

    private record DistributedRun(DistributedBatch.Report report, long elapsedNanos) {
    }

    private SocketBatchBenchmark() {
    }

    static String describeWorkload(List<DistributedBatch.Task> tasks) {
        return tasks.stream().map(task -> task.computers() + "/" + task.steps() + "/" + task.scenario())
                .collect(Collectors.joining("|"));
    }

    static String describePorts(List<Integer> ports) {
        return ports.stream().map(String::valueOf).collect(Collectors.joining("|"));
    }

    private static RequestCosts requestCosts(List<DistributedBatch.Attempt> attempts) {
        long failed = 0;
        long retried = 0;
        long connected = 0;
        long written = 0;
        long read = 0;
        for (var attempt : attempts) {
            if (attempt.outcome().status() != DistributedBatch.Status.COMPLETED) {
                failed += attempt.elapsedNanos();
            }
            if (attempt.outcome().attempts() > 1) {
                retried += attempt.elapsedNanos();
            }
            if (attempt.timing() != null) {
                connected += attempt.timing().connectNanos();
                written += attempt.timing().requestWriteNanos();
                read += attempt.timing().responseReadNanos();
            }
        }
        return new RequestCosts(failed, retried, connected, written, read);
    }

    static Timing timing(long[] samples) {
        Arrays.sort(samples);
        int size = samples.length;
        if (size == 0) {
            throw new IllegalArgumentException("At least one measured trial is required.");
        }
        double mean = 0;
        double squaredDifferences = 0;
        for (int index = 0; index < size; index++) {
            double delta = samples[index] - mean;
            mean += delta / (index + 1);
            squaredDifferences += delta * (samples[index] - mean);
        }
        int middle = size / 2;
        double median = size % 2 == 0
                ? samples[middle - 1] / 2.0 + samples[middle] / 2.0 : samples[middle];
        return new Timing(samples[0], samples[size - 1], mean, median, Math.sqrt(squaredDifferences / size));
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
