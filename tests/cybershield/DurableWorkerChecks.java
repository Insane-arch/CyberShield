package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public final class DurableWorkerChecks {
    public static void main(String[] args) throws Exception {
        Path directory = Files.createTempDirectory("cybershield-worker-restart-");
        var original = new DistributedBatch.Task(21, 9, 0);
        UUID execution = UUID.fromString("e8370694-feba-42c1-beb2-e2fa4567a961");
        int port;
        int health;
        var loopback = InetAddress.getByName("127.0.0.1");
        try (var first = new ServerSocket(0, 1, loopback); var second = new ServerSocket(0, 1, loopback)) {
            port = first.getLocalPort();
            health = second.getLocalPort();
        }
        Process worker = start(directory, port, health, 1);
        try {
            try (var socket = new Socket(loopback, port)) {
                send(socket, execution, original);
            }
            check(worker.waitFor(10, TimeUnit.SECONDS) && (worker.exitValue() == 0 || worker.exitValue() == 1),
                    "First worker did not finish its interrupted session.");
            check(Files.readString(directory.resolve("worker-1.log")).contains("CS_DURABLE_TASK_V1 reused=false"),
                    "First worker did not publish the result before reply delivery.");
            worker = start(directory, port, health, 4);
            var request = new DistributedBatch.Request(java.util.List.of(original),
                    java.util.List.of(new InetSocketAddress(loopback, port)),
                    new DistributedBatch.Options(3000, 3000, 0, 1, WorkerProtocol.FRAMED_DURABLE_V1));
            for (int attempt = 0; attempt < 2; attempt++) {
                var report = DistributedBatch.runDurable(request, DistributedBatch.Scheduling.DYNAMIC, execution,
                        result -> {});
                check(report.results().getFirst().status() == DistributedBatch.Status.COMPLETED,
                        "Scheduler did not get a verified result from the restarted worker.");
            }
            try (var socket = new Socket(loopback, port)) {
                socket.setSoTimeout(3000);
                var output = new DataOutputStream(socket.getOutputStream());
                output.writeInt(1);
                new WorkerTaskMessage(1, original).writeTo(output);
                output.flush();
                check(WorkerResponse.readFrom(new DataInputStream(socket.getInputStream()), 1, 21).compromisedCount() == 10,
                        "Legacy request changed under durable opt-in.");
            }
            try (var socket = new Socket(loopback, port)) {
                var input = send(socket, execution, new DistributedBatch.Task(21, 10, 0));
                try {
                    WorkerProtocol.FRAMED_DURABLE_V1.readResult(input, 1, 21);
                    throw new AssertionError("Conflicting workload received a result.");
                } catch (EOFException expected) {
                    // Protocol refusals close the session.
                }
            }
            check(worker.waitFor(10, TimeUnit.SECONDS) && worker.exitValue() == 1,
                    "Restarted worker did not report the conflicting session.");
            var log = Files.readString(directory.resolve("worker-4.log"));
            check(log.lines().filter("CS_DURABLE_TASK_V1 reused=true"::equals).count() == 2
                    && !log.contains("CS_DURABLE_TASK_V1 reused=false") && log.contains("another workload"),
                    "Restarted worker did not avoid two scheduled computations and reject the conflict.");
        } finally {
            if (worker.isAlive()) {
                worker.destroyForcibly();
                worker.waitFor(5, TimeUnit.SECONDS);
            }
        }
        System.out.println("PASS: durable loopback worker replay after restart and lost response");
    }

    private static Process start(Path directory, int port, int health, int sessions) throws Exception {
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var log = directory.resolve("worker-" + sessions + ".log");
        var process = new ProcessBuilder(java, "-Dcybershield.durableResultsDirectory=" + directory,
                "-cp", System.getProperty("java.class.path"), WorkerServer.class.getName(), "127.0.0.1",
                Integer.toString(port), "3000", Integer.toString(sessions), Integer.toString(health))
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
        try {
            var endpoint = new InetSocketAddress("127.0.0.1", health);
            while (WorkerHealth.check(endpoint, 200).state() != WorkerHealth.State.READY) {
                check(process.isAlive() && System.nanoTime() < deadline, "Worker did not start: " + log);
                Thread.sleep(15);
            }
            return process;
        } catch (Exception | AssertionError failure) {
            process.destroyForcibly();
            throw failure;
        }
    }

    private static DataInputStream send(Socket socket, UUID execution, DistributedBatch.Task task) throws Exception {
        socket.setSoTimeout(3000);
        var input = new DataInputStream(socket.getInputStream());
        var output = new DataOutputStream(socket.getOutputStream());
        WorkerProtocol.FRAMED_DURABLE_V1.negotiate(input, output, 1);
        WorkerProtocol.writeDurableTask(output, new WorkerProtocol.DurableTask(new WorkerTaskMessage(1, task),
                DurableTaskIdentity.forTask(execution, 1, task)));
        output.flush();
        return input;
    }

    private static void check(boolean passed, String message) {
        if (!passed) {
            throw new AssertionError(message);
        }
    }
}
