package cybershield;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.util.List;

public final class SocketBatchBenchmarkChecks {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        var endpoints = List.of(new InetSocketAddress(loopback, 5001), new InetSocketAddress(loopback, 5002));
        var request = new DistributedBatch.Request(DistributedBatch.chainWorkload(3, 0, 4), endpoints,
                new DistributedBatch.Options(1000, 1000, 1));
        var config = new SocketBatchBenchmark.Configuration(request, DistributedBatch.Scheduling.DYNAMIC, 1, 2);
        for (int trials : new int[] {0, -1}) {
            try {
                new SocketBatchBenchmark.Configuration(request, config.scheduling(), 1, trials);
                throw new AssertionError("Accepted invalid measured trial count: " + trials);
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("positive trials"), "Wrong measured trial count diagnostic.");
            }
        }
        var lost = new DistributedBatch.Result(1, endpoints.get(0), 1, DistributedBatch.Status.TRANSPORT_FAILURE,
                null, "connection closed", DistributedBatch.FailureKind.CONNECTION_CLOSED);
        var recovered = new DistributedBatch.Result(1, endpoints.get(1), 2, DistributedBatch.Status.COMPLETED,
                1, null, null);
        var batch = new DistributedBatch.Report(List.of(recovered), List.of(
                new DistributedBatch.WorkerStats(endpoints.get(0), 3, 3, 100, null),
                new DistributedBatch.WorkerStats(endpoints.get(1), 1, 1, 100, null)), 40,
                List.of(new DistributedBatch.Attempt(lost, 3),
                        new DistributedBatch.Attempt(recovered, 7, new DistributedBatch.ExchangeTiming(1, 2, 3))));
        for (var timings : List.of(new long[] {-1, 0}, new long[] {0, -1})) {
            try {
                new SocketBatchBenchmark.Trial(true, timings[0], timings[1], batch);
                throw new AssertionError("Accepted a negative benchmark duration.");
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("nonnegative"), "Wrong duration diagnostic.");
            }
        }
        var report = new SocketBatchBenchmark.Report(config, List.of(
                new SocketBatchBenchmark.Trial(true, 100, 50, batch),
                new SocketBatchBenchmark.Trial(false, 300, 150, batch)));
        var summary = report.summarize();
        check(summary.sequential().equals(new SocketBatchBenchmark.Timing(100, 300, 200, 200, 100)),
                "Unexpected sequential timing summary");
        check(summary.distributed().equals(new SocketBatchBenchmark.Timing(50, 150, 100, 100, 50)),
                "Unexpected TCP timing summary");
        check(summary.speedup() == 2 && summary.efficiency() == 1 && summary.tasksPerSecond() == 40_000_000
                && summary.averageCompletedTaskSpread() == 2, "Unexpected benchmark ratios or worker spread");

        var oneTrial = new SocketBatchBenchmark.Configuration(request, config.scheduling(), 0, 1);
        var measurements = List.of(new SocketBatchBenchmark.Trial(true, 100, 0, batch));
        try {
            new SocketBatchBenchmark.Report(config, measurements);
            throw new AssertionError("Accepted an incomplete benchmark report.");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("measured TCP trial"), "Wrong trial count diagnostic.");
        }
        var zero = new SocketBatchBenchmark.Report(oneTrial, measurements).summarize();
        check(Double.isNaN(zero.speedup()) && Double.isNaN(zero.efficiency())
                && Double.isNaN(zero.tasksPerSecond()), "Zero TCP duration produced a defined ratio.");

        var directory = Files.createTempDirectory("cybershield-benchmark-check-");
        var csv = directory.resolve("result.csv");
        try {
            check(report.exportCsv(csv).equals(csv), "Unexpected CSV destination");
            var lines = Files.readAllLines(csv);
            check(lines.size() == 3 && lines.get(0).split(",").length == lines.get(1).split(",").length,
                    "Expected a header and one row for each measured trial");
            check(lines.get(1).equals("1,sequential,DYNAMIC,2,4,3/0/0|3/0/1|3/0/2|3/0/0,1,100,50,40,2,1,1,3,7,1,2,3,1,0,"
                            + "LEGACY,5001|5002"),
                    "CSV omitted trial metadata or request timing");
            try {
                report.exportCsv(csv);
                throw new AssertionError("Benchmark overwrote an existing result");
            } catch (FileAlreadyExistsException expected) {
                check(Files.readAllLines(csv).equals(lines), "Existing measurements changed");
            }
        } finally {
            Files.deleteIfExists(csv);
            Files.delete(directory);
        }
        System.out.println("PASS: Benchmark calculations, trial CSV and preservation of prior evidence");
    }
}
