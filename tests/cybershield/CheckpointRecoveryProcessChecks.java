package cybershield;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class CheckpointRecoveryProcessChecks {
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("cybershield-cross-jvm-checkpoint-");
        try {
            try (Worker first = startWorker()) {
                check(runClient("start", directory, first.port()).contains("PASS durable result before interruption"),
                        "First client did not interrupt after its durable result");
                first.verify(1);
            }
            int lastPort;
            try (Worker replacement = startWorker()) {
                lastPort = replacement.port();
                check(runClient("resume", directory, lastPort).contains("PASS restored 1 and ran 4"),
                        "Replacement client did not replay exactly the pending work");
                replacement.verify(4);
            }
            check(runClient("read", directory, lastPort).contains("PASS restored 5 and ran 0"),
                    "Completed checkpoint could not be read without a worker");
        } finally {
            Files.deleteIfExists(directory.resolve("tasks.cscp"));
            Files.deleteIfExists(directory.resolve("tasks.cscp.lock"));
            Files.delete(directory);
        }
        System.out.println("PASS: Separate client JVMs persisted, resumed and reread one TCP checkpoint.");
    }

    public static final class Client {
        public static void main(String[] args) throws Exception {
            String mode = args[0];
            boolean start = mode.equals("start");
            Path directory = Path.of(args[1]);
            int port = Integer.parseInt(args[2]);
            var tasks = DistributedBatch.chainWorkload(20, 19, 5);
            var request = new DistributedBatch.Request(tasks, List.of(new InetSocketAddress("127.0.0.1", port)),
                    new DistributedBatch.Options(1500, 2000, 0, start ? 1 : 4, WorkerProtocol.FRAMED_V1));
            var configuration = new CheckpointedBatch.Configuration(directory, start ? 1 : 3, !start);
            try {
                var results = CheckpointedBatch.run(request, configuration, progress -> {
                    if (start && progress.taskId() == 1 && progress.status() == DistributedBatch.Status.COMPLETED) {
                        Thread.currentThread().interrupt();
                    }
                });
                check(!start && results.size() == tasks.size(), "Invalid checkpoint recovery result");
                int restored = mode.equals("read") ? 5 : 1;
                for (int index = 0; index < results.size(); index++) {
                    var result = results.get(index);
                    check(result.taskId() == index + 1 && result.restored() == (index < restored)
                            && result.status() == DistributedBatch.Status.COMPLETED
                            && result.compromisedCount() == tasks.get(index).sequentialTotal(), "Incorrect resumed task");
                }
                System.out.printf("PASS restored %d and ran %d%n", restored, results.size() - restored);
            } catch (InterruptedException expected) {
                check(start && Files.isRegularFile(configuration.checkpointFile()), "Unexpected interrupted checkpoint");
                System.out.println("PASS durable result before interruption");
            }
        }
    }

    private static String runClient(String mode, Path directory, int port) throws Exception {
        Process process = new ProcessBuilder(JAVA, "-cp", System.getProperty("java.class.path"),
                Client.class.getName(), mode, directory.toString(), Integer.toString(port)).redirectErrorStream(true).start();
        try {
            check(process.waitFor(10, TimeUnit.SECONDS), "Checkpoint client exceeded its deadline");
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            check(process.exitValue() == 0, "Checkpoint client failed: " + output);
            return output;
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(3, TimeUnit.SECONDS);
            }
        }
    }

    private static Worker startWorker() throws Exception {
        var loopback = InetAddress.getByName("127.0.0.1");
        InetSocketAddress simulation;
        InetSocketAddress health;
        try (var worker = new ServerSocket(0, 1, loopback); var monitor = new ServerSocket(0, 1, loopback)) {
            simulation = (InetSocketAddress) worker.getLocalSocketAddress();
            health = (InetSocketAddress) monitor.getLocalSocketAddress();
        }
        var worker = new Worker(WorkerHealthIntegrationChecks.startWorker(JAVA, simulation, health, 1, "127.0.0.1"),
                simulation.getPort());
        try {
            WorkerHealthIntegrationChecks.awaitHealth(health, WorkerHealth.State.READY);
            return worker;
        } catch (Exception | Error failure) {
            worker.close();
            throw failure;
        }
    }

    private record Worker(Process process, int port) implements AutoCloseable {
        void verify(int tasks) throws Exception {
            check(process.waitFor(5, TimeUnit.SECONDS), "Checkpoint worker exceeded its deadline");
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            check(process.exitValue() == 0 && output.contains("Tasks in successful sessions: " + tasks),
                    "Checkpoint worker executed unexpected work: " + output);
        }

        @Override
        public void close() throws InterruptedException {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(3, TimeUnit.SECONDS);
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
