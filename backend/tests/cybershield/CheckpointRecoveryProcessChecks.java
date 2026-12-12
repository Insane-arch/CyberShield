package cybershield;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class CheckpointRecoveryProcessChecks {
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("cybershield-cross-jvm-checkpoint-");
        try {
            verifyMissingCheckpoint(directory);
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
            verifyExclusiveOwnership(directory, lastPort);
            verifyInterruptedWrite(directory, lastPort);
            verifyAtomicReplacementFailure(directory, lastPort);
            verifyAbruptClientExit(directory);
        } finally {
            Files.deleteIfExists(directory.resolve("tasks.cscp"));
            Files.deleteIfExists(directory.resolve("tasks.cscp.lock"));
            Files.delete(directory);
        }
        System.out.println("PASS: Separate client JVMs persisted, resumed and reread one TCP checkpoint.");
    }

    private static void verifyMissingCheckpoint(Path directory) throws Exception {
        try (var unused = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            var endpoint = (InetSocketAddress) unused.getLocalSocketAddress();
            var request = new DistributedBatch.Request(DistributedBatch.chainWorkload(8, 7, 1),
                    List.of(endpoint), new DistributedBatch.Options(100, 100, 0));
            var resume = new CheckpointedBatch.Configuration(directory, 1, true);
            try {
                CheckpointedBatch.run(request, resume, progress -> {
                    throw new AssertionError("Missing checkpoint reached the workload.");
                });
                throw new AssertionError("Resumed without a checkpoint file.");
            } catch (IOException expected) {
                check(expected.getMessage().contains("Resume requires an existing checkpoint file.")
                        && Files.notExists(resume.checkpointFile()), "Wrong missing-checkpoint diagnostic.");
            }
        }
    }

    private static void verifyAbruptClientExit(Path parent) throws Exception {
        Path directory = Files.createTempDirectory(parent, "abrupt-");
        try {
            try (var first = startWorker()) {
                String output = runClient("abrupt", directory, first.port(), 73);
                check(output.contains("HALT with a durable result and partial staging file"),
                        "Fixture did not stop during a staged write: " + output);
                first.verify(1);
            }
            try (var files = Files.list(directory)) {
                check(files.filter(path -> path.getFileName().toString().endsWith(".tmp")).count() == 1,
                        "The halted process should leave one unfinished staging file");
            }
            try (var replacement = startWorker()) {
                check(runClient("resume", directory, replacement.port()).contains("PASS restored 1 and ran 4"),
                        "Restart did not recover the durable result after abrupt exit");
                replacement.verify(4);
            }
        } finally {
            try (var files = Files.list(directory)) {
                for (Path file : files.toList()) {
                    Files.delete(file);
                }
            }
            Files.delete(directory);
        }
    }

    private static void verifyAtomicReplacementFailure(Path directory, int port) throws Exception {
        Path checkpoint = directory.resolve("tasks.cscp");
        byte[] durable = Files.readAllBytes(checkpoint);
        try {
            CheckpointPublisher.publish(checkpoint, ByteBuffer.wrap(durable), true, (file, data) -> {
                while (data.hasRemaining()) {
                    file.write(data);
                }
            }, (staged, destination) -> {
                check(Files.size(staged) == durable.length, "Attempted replacement before staging all bytes");
                throw new java.nio.file.AtomicMoveNotSupportedException(staged.toString(), destination.toString(),
                        "fixture filesystem");
            });
            throw new AssertionError("Ignored unavailable atomic replacement");
        } catch (IOException expected) {
            check(expected.getMessage().contains("must support atomic replacement")
                    && expected.getCause() instanceof java.nio.file.AtomicMoveNotSupportedException,
                    "Lost the atomic replacement failure diagnostic");
        }
        check(Arrays.equals(durable, Files.readAllBytes(checkpoint)), "Atomic replacement failure changed durable bytes");
        try (var children = Files.list(directory)) {
            check(children.noneMatch(file -> file.getFileName().toString().endsWith(".tmp")),
                    "An unsuccessful replacement leaked its staging file");
        }
        check(runClient("read", directory, port).contains("PASS restored 5 and ran 0"),
                "Restart failed after an unsupported atomic replacement");
    }

    private static void verifyInterruptedWrite(Path directory, int port) throws Exception {
        Path checkpoint = directory.resolve("tasks.cscp");
        byte[] durable = Files.readAllBytes(checkpoint);
        try {
            CheckpointPublisher.publish(checkpoint, ByteBuffer.wrap(durable), true, (file, data) -> {
                file.write(data.slice(0, data.remaining() / 2));
                throw new java.nio.channels.ClosedByInterruptException();
            });
            throw new AssertionError("Published an interrupted checkpoint write");
        } catch (java.nio.channels.ClosedByInterruptException expected) {
            check(Arrays.equals(durable, Files.readAllBytes(checkpoint)), "Interrupted write changed durable bytes");
        }
        try {
            CheckpointPublisher.publish(checkpoint, ByteBuffer.wrap(durable), true,
                    (file, data) -> file.write(data.slice(0, 1)));
            throw new AssertionError("Published an incomplete staging file");
        } catch (IOException failure) {
            check(failure.getMessage().contains("Incomplete checkpoint staging file"), "Wrong partial-write diagnostic");
        }
        try (var children = Files.list(directory)) {
            check(children.noneMatch(file -> file.getFileName().toString().endsWith(".tmp")),
                    "A handled interrupted write leaked its staging file");
        }
        Path orphan = Files.createTempFile(directory, "tasks-", ".tmp");
        try {
            Files.write(orphan, Arrays.copyOf(durable, durable.length / 2));
            check(runClient("read", directory, port).contains("PASS restored 5 and ran 0"),
                    "Restart did not preserve the committed checkpoint beside an abandoned staging file");
            check(Files.isRegularFile(orphan), "Restart modified an abandoned staging file");
        } finally {
            Files.delete(orphan);
        }
    }

    public static final class Client {
        public static void main(String[] args) throws Exception {
            String mode = args[0];
            boolean start = mode.equals("start") || mode.equals("abrupt");
            Path directory = Path.of(args[1]);
            int port = Integer.parseInt(args[2]);
            var tasks = DistributedBatch.chainWorkload(20, 19, 5);
            var request = new DistributedBatch.Request(tasks, List.of(new InetSocketAddress("127.0.0.1", port)),
                    new DistributedBatch.Options(1500, 2000, 0, start ? 1 : 4, WorkerProtocol.FRAMED_V1));
            var configuration = new CheckpointedBatch.Configuration(directory, start ? 1 : 3, !start);
            try {
                var results = CheckpointedBatch.run(request, configuration, progress -> {
                    if (start && progress.taskId() == 1 && progress.status() == DistributedBatch.Status.COMPLETED) {
                        if (mode.equals("abrupt")) {
                            haltDuringStaging(configuration.checkpointFile());
                        }
                        Thread.currentThread().interrupt();
                    }
                    if (mode.equals("hold") && progress.taskId() == 1) {
                        System.out.println("LOCK HELD");
                        try {
                            if (System.in.read() != 1) {
                                throw new IOException("Missing lock release signal");
                            }
                        } catch (IOException failure) {
                            throw new UncheckedIOException(failure);
                        }
                    }
                });
                check(!start && results.size() == tasks.size(), "Invalid checkpoint recovery result");
                int restored = mode.equals("read") || mode.equals("hold") ? 5 : 1;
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
            } catch (IOException failure) {
                if (!mode.equals("refuse") || !failure.getMessage().contains("already owns this checkpoint directory")) {
                    throw failure;
                }
                System.out.println("PASS competing checkpoint owner refused");
            }
        }

        private static void haltDuringStaging(Path checkpoint) {
            try {
                var durable = ByteBuffer.wrap(Files.readAllBytes(checkpoint));
                CheckpointPublisher.publish(checkpoint, durable, true, (file, contents) -> {
                    ByteBuffer partial = contents.slice(0, contents.remaining() / 2);
                    while (partial.hasRemaining()) {
                        file.write(partial);
                    }
                    file.force(true);
                    System.out.println("HALT with a durable result and partial staging file");
                    System.out.flush();
                    Runtime.getRuntime().halt(73);
                });
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
        }
    }

    private static String runClient(String mode, Path directory, int port) throws Exception {
        return runClient(mode, directory, port, 0);
    }

    private static String runClient(String mode, Path directory, int port, int expectedExit) throws Exception {
        Process process = startClient(mode, directory, port);
        try {
            check(process.waitFor(10, TimeUnit.SECONDS), "Checkpoint client exceeded its deadline");
            String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            check(process.exitValue() == expectedExit, "Unexpected checkpoint client exit: " + output);
            return output;
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(3, TimeUnit.SECONDS);
            }
        }
    }

    private static Process startClient(String mode, Path directory, int port) throws IOException {
        return new ProcessBuilder(JAVA, "-cp", System.getProperty("java.class.path"), Client.class.getName(),
                mode, directory.toString(), Integer.toString(port)).redirectErrorStream(true).start();
    }

    private static void verifyExclusiveOwnership(Path directory, int port) throws Exception {
        Path checkpoint = directory.resolve("tasks.cscp");
        byte[] durable = Files.readAllBytes(checkpoint);
        Process owner = startClient("hold", directory, port);
        try {
            var marker = CompletableFuture.supplyAsync(() -> {
                try {
                    return owner.inputReader().readLine();
                } catch (IOException failure) {
                    throw new UncheckedIOException(failure);
                }
            }).get(5, TimeUnit.SECONDS);
            check("LOCK HELD".equals(marker), "Owner did not acquire the checkpoint lock: " + marker);
            check(runClient("refuse", directory, port).contains("PASS competing checkpoint owner refused"),
                    "A second process acquired the occupied checkpoint");
            check(Arrays.equals(durable, Files.readAllBytes(checkpoint)), "Competing owner changed the checkpoint");
            try (var release = owner.getOutputStream()) {
                release.write(1);
            }
            check(owner.waitFor(5, TimeUnit.SECONDS) && owner.exitValue() == 0, "Original owner failed to release");
        } finally {
            if (owner.isAlive()) {
                owner.destroyForcibly();
                owner.waitFor(3, TimeUnit.SECONDS);
            }
        }
        check(runClient("read", directory, port).contains("PASS restored 5 and ran 0"),
                "A new client could not acquire the released checkpoint");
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
