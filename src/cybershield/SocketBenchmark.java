package cybershield;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Command-line entry point for the paired socket benchmark. */
public final class SocketBenchmark {
    private static final String USAGE = "Usage: java -cp out cybershield.SocketBenchmark "
            + "computers steps tasks warmups trials {dynamic|contiguous|round_robin} csv host port [host port ...]";

    private SocketBenchmark() {
    }

    public static void main(String[] args) throws InterruptedException {
        if (args.length == 1 && "--help".equals(args[0])) {
            System.out.println(USAGE);
            return;
        }
        if (args.length < 9 || (args.length - 7) % 2 != 0) {
            System.err.println(USAGE);
            System.exit(2);
            return;
        }
        try {
            var configuration = configuration(args);
            var report = SocketBatchBenchmark.run(configuration);
            Path evidence = report.exportCsv(Path.of(args[6]));
            printReport(report, evidence);
        } catch (IllegalArgumentException failure) {
            System.err.println("Configuration error: " + failure.getMessage());
            System.err.println(USAGE);
            System.exit(2);
        } catch (IOException | IllegalStateException failure) {
            System.err.println("Benchmark failed: " + failure.getMessage());
            System.exit(1);
        }
    }

    private static SocketBatchBenchmark.Configuration configuration(String[] args) {
        int computers = Integer.parseInt(args[0]);
        int steps = Integer.parseInt(args[1]);
        int tasks = Integer.parseInt(args[2]);
        int warmups = Integer.parseInt(args[3]);
        int trials = Integer.parseInt(args[4]);
        var scheduling = DistributedBatch.Scheduling.valueOf(args[5].toUpperCase(Locale.ROOT));
        List<InetSocketAddress> endpoints = new ArrayList<>();
        for (int index = 7; index < args.length; index += 2) {
            String host = args[index].trim();
            if (host.isEmpty()) {
                throw new IllegalArgumentException("Worker host cannot be empty.");
            }
            endpoints.add(new InetSocketAddress(host, Integer.parseInt(args[index + 1])));
        }
        var request = new DistributedBatch.Request(DistributedBatch.chainWorkload(computers, steps, tasks),
                endpoints, new DistributedBatch.Options(5000, 10000, 0,
                        Integer.parseInt(System.getProperty("cybershield.connectionBatchSize", "1")),
                        WorkerProtocol.valueOf(System.getProperty("cybershield.workerProtocol", "LEGACY")
                                .toUpperCase(Locale.ROOT))));
        return new SocketBatchBenchmark.Configuration(request, scheduling, warmups, trials);
    }

    private static void printReport(SocketBatchBenchmark.Report report, Path evidence) {
        var summary = report.summarize();
        var configuration = report.configuration();
        var endpoints = configuration.request().endpoints();
        System.out.printf("Verified %d warmup and %d measured pairs of %d tasks with %d workers.%n",
                configuration.warmups(), configuration.trials(), configuration.request().tasks().size(),
                endpoints.size());
        printTiming("Sequential", summary.sequential());
        printTiming("TCP end-to-end", summary.distributed());
        System.out.printf(Locale.ROOT, "Speedup %.3fx, efficiency %.2f%%, throughput %.2f tasks/s%n",
                summary.speedup(), summary.efficiency() * 100, summary.tasksPerSecond());
        System.out.printf(Locale.ROOT, "Average completed-task spread: %.2f%n", summary.averageCompletedTaskSpread());
        System.out.printf("Established connections across measured trials: %d%n",
                report.trials().stream().mapToLong(trial -> trial.distributedReport().establishedConnections()).sum());
        for (int index = 0; index < endpoints.size(); index++) {
            int worker = index;
            long completed = report.trials().stream().map(trial -> trial.distributedReport().workers().get(worker))
                    .mapToLong(DistributedBatch.WorkerStats::completed).sum();
            long requestNanos = report.trials().stream().map(trial -> trial.distributedReport().workers().get(worker))
                    .mapToLong(DistributedBatch.WorkerStats::requestNanos).sum();
            System.out.printf(Locale.ROOT, "Worker %s: %d completed, %.3f ms cumulative request time%n",
                    WorkerExchange.endpointLabel(endpoints.get(worker)), completed, requestNanos / 1_000_000.0);
        }
        System.out.println("CSV file: " + evidence);
    }

    private static void printTiming(String label, SocketBatchBenchmark.Timing timing) {
        System.out.printf(Locale.ROOT, "%s (ms): min %.3f, max %.3f, mean %.3f, median %.3f, SD %.3f%n",
                label, timing.minimumNanos() / 1_000_000.0, timing.maximumNanos() / 1_000_000.0,
                timing.meanNanos() / 1_000_000.0, timing.medianNanos() / 1_000_000.0,
                timing.populationDeviationNanos() / 1_000_000.0);
    }
}
