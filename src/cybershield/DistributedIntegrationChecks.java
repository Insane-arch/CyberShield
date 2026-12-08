package cybershield;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.util.List;

public final class DistributedIntegrationChecks {
    private DistributedIntegrationChecks() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 2 || (args.length == 2 && !args[1].equals("--mpi"))) {
            throw new IllegalArgumentException("Supply the collaborator out class directory and optional --mpi.");
        }
        Path classes = Path.of(args[0]);
        runLoopback(classes);
        verifyCoordinatorContract(classes);
        if (args.length == 2) {
            verifyMpi(classes);
        }
        System.out.println("Distributed integration checks passed.");
    }

    private static void runLoopback(Path classes) throws Exception {
        var endpoints = reserveEndpoints();
        var configuration = new DistributedConfiguration(classes, endpoints, 1000, 2000);
        var coordinator = new DistributedCoordinatorService();
        for (int run = 0; run < 2; run++) {
            var result = coordinator.executeWithLoopbackWorkers(configuration, null);
            var comparison = DistributedComparison.verify(result);
            require(result.tasks().stream().map(DistributedResult.Task::remote).toList().equals(List.of(100, 1, 50)),
                    "Three result counts");
            require(comparison.tasksByExecutor().size() == 3 && comparison.speedup().isPresent(), "Allocation and timing");
        }
        try {
            coordinator.execute(configuration, null);
            throw new AssertionError("Expected the managed workers to have stopped.");
        } catch (NativeProcessExecutor.NativeProcessException failure) {
            require(failure.getStandardError().contains("worker requests failed"), "Missing-worker diagnostics");
        }
    }

    private static void verifyCoordinatorContract(Path classes) throws Exception {
        var configuration = new DistributedConfiguration(classes, reserveEndpoints(), 1000, 2000);
        var capture = new StringBuffer();
        var service = new DistributedCoordinatorService();
        var result = service.executeWithLoopbackWorkers(configuration, capture::append);
        String output = capture.toString();
        var valid = new NativeProcessResult(List.of("java"), output, "", 0, result.elapsed());
        require(result.equals(DistributedCoordinatorService.parse(valid, configuration)), "Pinned coordinator output");
        String worker = configuration.endpoints().getFirst().label();
        String firstRow = output.lines().filter(line -> line.startsWith("No defence") && line.contains(worker))
                .findFirst().orElseThrow();
        for (String invalid : List.of(output.replace(firstRow, ""), output + "\n" + firstRow,
                output.replace(firstRow, firstRow.replace("YES", "NO")),
                output.replace(firstRow, firstRow.replace("100", "101")))) {
            var process = new NativeProcessResult(List.of("java"), invalid, "", 0, result.elapsed());
            try {
                DistributedCoordinatorService.parse(process, configuration);
                throw new AssertionError("Unverified coordinator row was accepted.");
            } catch (IOException expected) {
                require(expected.getMessage().contains(worker), "Endpoint identified in parser diagnostic");
            }
        }
    }

    private static void verifyMpi(Path classes) throws Exception {
        var service = new MpjExecutionService();
        for (int ranks : new int[]{1, 3, 5, 12}) {
            var config = new MpjConfiguration(classes, ranks, MpjConfiguration.DEFAULT_TIMEOUT);
            var capture = new StringBuffer();
            var result = service.execute(config, capture::append);
            var verified = DistributedComparison.verify(result);
            require(result.tasks().size() == 12 && verified.tasksByExecutor().size() == ranks, "Verified MPI tasks and rank count");
            require(result.tasks().getLast().executor().equals("Rank " + (ranks - 1)), "Last rank owns a task");
            var partial = new NativeProcessResult(List.of("java"), capture.toString().replaceFirst("PASS", "FAIL"),
                    "", 0, result.elapsed());
            try {
                MpjExecutionService.parse(partial, config);
                throw new AssertionError("MPI accepted an unsuccessful task.");
            } catch (IOException expected) {
                require(expected.getMessage().contains("Unverified MPI result"), "MPI task failure diagnostic");
            }
        }
    }

    private static List<DistributedConfiguration.Endpoint> reserveEndpoints() throws IOException {
        String host = "127.0.0.1";
        InetAddress loopback = InetAddress.getByName(host);
        try (var first = new ServerSocket(0, 1, loopback);
             var second = new ServerSocket(0, 1, loopback);
             var third = new ServerSocket(0, 1, loopback)) {
            return List.of(new DistributedConfiguration.Endpoint(host, first.getLocalPort()),
                    new DistributedConfiguration.Endpoint(host, second.getLocalPort()),
                    new DistributedConfiguration.Endpoint(host, third.getLocalPort()));
        }
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name);
        }
    }
}
