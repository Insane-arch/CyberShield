package cybershield;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class DistributedBackendMatrixChecks {
    private static final Duration DEADLINE = Duration.ofSeconds(30);

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception {
        var environment = MpjBatchExecution.Environment.discover(Path.of(args[1]));
        verifySparseExchange(Path.of(args[0]), environment);
        int computers = 11;
        int steps = 8;
        var workload = DistributedBatch.chainWorkload(computers, steps, 3);
        var sequential = workload.stream().map(DistributedBatch.Task::sequentialTotal).toList();
        check(sequential.equals(List.of(9, 1, 5)), "Unexpected sequential matrix baseline");
        verifyTcp(workload, sequential);

        var batch = new MpjBatchExecution.Configuration(environment, 5, computers, steps, workload.size(), true,
                DEADLINE);
        var batchTotals = MpjBatchExecution.run(batch, line -> {}).result().tasks().stream()
                .map(MpjBatchResult.Task::workerTotal).toList();
        check(batchTotals.equals(sequential), "Independent MPI workload disagrees with sequential and TCP");
        var modes = MpjGraphResult.Exchange.values();
        for (int index = 0; index < workload.size(); index++) {
            var task = workload.get(index);
            var graph = new MpjGraphExecution.Configuration(environment, 3, computers, steps, task.scenario(),
                    modes[index], false, DEADLINE);
            var result = MpjGraphExecution.run(graph, line -> {}).result();
            check(result.compromised() == sequential.get(index),
                    "Partitioned MPI graph disagrees with sequential and TCP for scenario " + task.scenario());
        }
        verifyInterruptedGraph(environment);
        System.out.println("PASS: Sequential, legacy TCP, framed TCP, independent MPI and three graph modes agree");
    }

    public static void verifySparseExchange(Path testClasses, MpjBatchExecution.Environment environment)
            throws Exception {
        var javaExecutable = Path.of(System.getProperty("java.home"), "bin", "java");
        var starter = environment.mpjHome().resolve("lib/starter.jar");
        String classpath = String.join(java.io.File.pathSeparator, testClasses.toString(),
                environment.classes().resolve("mpi").toString(), environment.classes().toString());
        var launcher = new ProcessBuilder(javaExecutable.toString(), "-jar", starter.toString(), "-np", "5", "-dev", "multicore",
                "-cp", classpath, "cybershieldmpi.GraphSparseExchangeChecks").redirectErrorStream(true);
        launcher.environment().put("MPJ_HOME", environment.mpjHome().toString());
        var run = MpjProcess.execute(launcher, DEADLINE, "sparse-exchange-checks", MpjOutputLimits.DEFAULT, ignored -> {});
        check(run.output().contains("SPARSE MPI PASS") && !MpjProcess.rankFailed(run.output()),
                "Sparse exchange did not verify each step: " + run.output());
    }

    private static void verifyTcp(List<DistributedBatch.Task> tasks, List<Integer> expected) throws Exception {
        var loopback = InetAddress.getByName("127.0.0.1");
        InetSocketAddress simulation;
        InetSocketAddress health;
        try (var socket = new ServerSocket(0, 1, loopback); var monitor = new ServerSocket(0, 1, loopback)) {
            simulation = (InetSocketAddress) socket.getLocalSocketAddress();
            health = (InetSocketAddress) monitor.getLocalSocketAddress();
        }
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process worker = WorkerHealthIntegrationChecks.startWorker(java, simulation, health, 2, "127.0.0.1");
        try {
            for (WorkerProtocol protocol : List.of(WorkerProtocol.LEGACY, WorkerProtocol.FRAMED_V1)) {
                WorkerHealthIntegrationChecks.awaitHealth(health, WorkerHealth.State.READY);
                var options = new DistributedBatch.Options(1000, 2000, 0, tasks.size(), protocol);
                var request = new DistributedBatch.Request(tasks, List.of(simulation), options);
                var result = DistributedBatch.run(request, response -> {});
                check(result.results().stream().map(DistributedBatch.Result::compromisedCount).toList().equals(expected)
                        && result.establishedConnections() == 1, "TCP matrix failed in mode " + protocol);
            }
            check(worker.waitFor(5, TimeUnit.SECONDS) && worker.exitValue() == 0, "Matrix worker failed cleanup");
            WorkerHealthIntegrationChecks.awaitHealth(health, WorkerHealth.State.UNREACHABLE);
        } finally {
            if (worker.isAlive()) {
                worker.destroyForcibly();
                worker.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }

    private static void verifyInterruptedGraph(MpjBatchExecution.Environment environment) throws Exception {
        var graph = new MpjGraphExecution.Configuration(environment, 4, 1000, 1000, 0,
                MpjGraphResult.Exchange.COLLECTIVE, false, DEADLINE);
        var launched = new CountDownLatch(1);
        var completed = new CountDownLatch(1);
        var execution = new FutureTask<>(() -> {
            try {
                MpjGraphExecution.runWithRankProgress(graph, new MpjGraphExecution.Checkpoints(null, 0, null),
                        line -> {}, event -> {
                    if (event.phase() == MpjRankEvent.Phase.STARTED) {
                        launched.countDown();
                    }
                    if (event.phase() == MpjRankEvent.Phase.COMPLETED) {
                        completed.countDown();
                    }
                });
                return false;
            } catch (InterruptedException expected) {
                return true;
            }
        });
        Thread caller = new Thread(execution, "interrupt-mpj-matrix");
        caller.setDaemon(true);
        caller.start();
        try {
            check(launched.await(8, TimeUnit.SECONDS), "MPJ graph launch did not report startup");
            var child = ProcessHandle.current().children().findFirst().orElseThrow();
            caller.interrupt();
            check(execution.get(5, TimeUnit.SECONDS), "Graph call did not return an interruption");
            check(completed.getCount() == 1, "Cancelled graph reported a completed rank");
            child.onExit().get(5, TimeUnit.SECONDS);
            check(!child.isAlive(), "Cancelled graph process remained alive");
        } finally {
            caller.interrupt();
            caller.join(5000);
        }
    }
}
