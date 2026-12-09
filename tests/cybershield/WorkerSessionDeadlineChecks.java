package cybershield;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class WorkerSessionDeadlineChecks {
    public static void main(String[] args) throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        verifyTimeout(loopback, 4000, 300, "Absolute worker session deadline exceeded");
        verifyTimeout(loopback, 300, 4000, "Worker read timeout exceeded");
        try (var worker = start(loopback, 4000, 1000, 2)) {
            verifyHealthySession(worker);
            Thread.sleep(1200);
            verifyHealthySession(worker);
            check(worker.await(0).contains("Successful sessions : 2"),
                    "A previous absolute deadline affected a new session");
        }
        System.out.println("PASS: Absolute and idle deadlines, scoped socket closure and timer reset.");
    }

    private static void verifyTimeout(InetAddress loopback, int idleMs, int sessionMs, String diagnostic)
            throws Exception {
        try (var worker = start(loopback, idleMs, sessionMs, 1); var client = new Socket()) {
            client.connect(worker.simulation(), 1000);
            client.setSoTimeout(3000);
            check(client.getInputStream().read() == -1, "Timed-out simulation socket stayed open");
            String output = worker.await(1);
            check(output.contains(diagnostic), "Wrong worker timeout diagnostic:\n" + output);
        }
    }

    static void verifyHealthySession(Worker worker) throws Exception {
        WorkerHealthIntegrationChecks.awaitHealth(worker.health(), WorkerHealth.State.READY);
        var request = new DistributedBatch.Request(DistributedBatch.chainWorkload(8, 7, 3),
                List.of(worker.simulation()), new DistributedBatch.Options(1000, 2000, 0, 3, WorkerProtocol.FRAMED_V1));
        var result = DistributedBatch.run(request, progress -> {});
        check(result.results().stream().map(DistributedBatch.Result::compromisedCount).toList()
                .equals(List.of(8, 1, 4)), "Healthy session changed the expected totals");
    }

    static Worker start(InetAddress address, int idleMs, int sessionMs, int sessions, String... options)
            throws Exception {
        InetSocketAddress simulation;
        InetSocketAddress health;
        try (var first = new ServerSocket(0, 1, address); var second = new ServerSocket(0, 1, address)) {
            simulation = (InetSocketAddress) first.getLocalSocketAddress();
            health = (InetSocketAddress) second.getLocalSocketAddress();
        }
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var command = new ArrayList<>(List.of(java, "-Dcybershield.sessionTimeoutMs=" + sessionMs));
        command.addAll(List.of(options));
        command.addAll(List.of("-cp", System.getProperty("java.class.path"), "cybershield.WorkerServer",
                address.getHostAddress(), Integer.toString(simulation.getPort()), Integer.toString(idleMs),
                Integer.toString(sessions), Integer.toString(health.getPort())));
        var worker = new Worker(new ProcessBuilder(command).redirectErrorStream(true).start(), simulation, health);
        try {
            WorkerHealthIntegrationChecks.awaitHealth(health, WorkerHealth.State.READY);
            return worker;
        } catch (Exception | Error failure) {
            worker.close();
            throw failure;
        }
    }

    record Worker(Process process, InetSocketAddress simulation, InetSocketAddress health) implements AutoCloseable {
        String await(int exitCode) throws Exception {
            check(process.waitFor(5, TimeUnit.SECONDS), "Worker did not exit after its configured sessions");
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            check(process.exitValue() == exitCode, "Unexpected worker process exit:\n" + output);
            return output;
        }

        @Override
        public void close() throws InterruptedException {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(3, TimeUnit.SECONDS);
            }
        }
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
