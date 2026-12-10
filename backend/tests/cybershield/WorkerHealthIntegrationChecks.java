package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class WorkerHealthIntegrationChecks {
    static void awaitHealth(InetSocketAddress endpoint, WorkerHealth.State expected) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
        WorkerHealth.Observation last;
        do {
            last = WorkerHealth.check(endpoint, 200);
            if (last.state() == expected) {
                return;
            }
            Thread.sleep(20);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Expected worker state " + expected + ", received " + last);
    }

    static Process startWorker(String java, InetSocketAddress simulation, InetSocketAddress health,
            int sessions, String allowedPeers) throws java.io.IOException {
        return new ProcessBuilder(java, "-Dcybershield.allowedPeers=" + allowedPeers,
                "-cp", System.getProperty("java.class.path"), "cybershield.WorkerServer",
                simulation.getAddress().getHostAddress(), String.valueOf(simulation.getPort()), "5000",
                String.valueOf(sessions), String.valueOf(health.getPort())).redirectErrorStream(true).start();
    }

    private static void verifyDeniedPeer(String java, InetSocketAddress simulation, InetSocketAddress health)
            throws Exception {
        Process worker = startWorker(java, simulation, health, 1, "127.0.0.2");
        try {
            awaitHealth(health, WorkerHealth.State.READY);
            try (Socket socket = new Socket()) {
                socket.connect(simulation, 1000);
                socket.setSoTimeout(2000);
                if (socket.getInputStream().read() != -1) {
                    throw new AssertionError("Disallowed peer received session data.");
                }
            }
            if (!worker.waitFor(5, TimeUnit.SECONDS) || worker.exitValue() != 1) {
                throw new AssertionError("Rejected connection should consume one configured session.");
            }
            String output = new String(worker.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!output.contains("Protocol violation PEER_DENIED") || !output.contains("Failed sessions     : 1")
                    || !output.contains("CS_WORKER_SESSION_V1 1 DENIED 0")) {
                throw new AssertionError("Peer refusal missing from worker output.\n" + output);
            }
            awaitHealth(health, WorkerHealth.State.UNREACHABLE);
        } finally {
            if (worker.isAlive()) {
                worker.destroyForcibly();
                worker.waitFor(5, TimeUnit.SECONDS);
            }
        }
    }

    public static void main(String[] args) throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        InetSocketAddress simulation;
        InetSocketAddress health;
        try (ServerSocket first = new ServerSocket(0, 1, loopback);
                ServerSocket second = new ServerSocket(0, 1, loopback)) {
            simulation = (InetSocketAddress) first.getLocalSocketAddress();
            health = (InetSocketAddress) second.getLocalSocketAddress();
        }
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process worker = startWorker(java, simulation, health, 2, "127.0.0.1");
        try {
            awaitHealth(health, WorkerHealth.State.READY);
            awaitHealth(health, WorkerHealth.State.READY);
            try (Socket socket = new Socket()) {
                socket.connect(simulation, 1000);
                socket.setSoTimeout(2000);
                var output = new DataOutputStream(socket.getOutputStream());
                output.writeInt(1);
                output.flush();
                awaitHealth(health, WorkerHealth.State.BUSY);

                var task = new DistributedBatch.Task(100, 99, NetworkFactory.PROTECTION);
                new WorkerTaskMessage(1, task).writeTo(output);
                output.flush();
                var input = new DataInputStream(socket.getInputStream());
                if (WorkerResponse.readFrom(input, 1, 100).compromisedCount() != 50) {
                    throw new AssertionError("Simulation total changed with monitoring enabled.");
                }
            }
            awaitHealth(health, WorkerHealth.State.READY);
            var tasks = DistributedBatch.chainWorkload(20, 19, 3);
            var request = new DistributedBatch.Request(tasks, List.of(simulation),
                    new DistributedBatch.Options(1000, 2000, 0, 3, WorkerProtocol.FRAMED_V1));
            var batch = DistributedBatch.run(request, result -> {});
            if (batch.establishedConnections() != 1 || batch.results().size() != tasks.size()) {
                throw new AssertionError("Framed tasks did not share one connection.");
            }
            for (var result : batch.results()) {
                if (result.status() != DistributedBatch.Status.COMPLETED
                        || result.compromisedCount() != tasks.get(result.taskId() - 1).sequentialTotal()) {
                    throw new AssertionError("Framed result differs from the sequential reference: " + result);
                }
            }
            if (!worker.waitFor(5, TimeUnit.SECONDS) || worker.exitValue() != 0) {
                throw new AssertionError("Two-session worker did not exit successfully.");
            }
            String output = new String(worker.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!output.contains("Accepted sessions   : 2") || !output.contains("Successful sessions : 2")) {
                throw new AssertionError("Health checks changed simulation accounting.\n" + output);
            }
            awaitHealth(health, WorkerHealth.State.UNREACHABLE);
        } finally {
            if (worker.isAlive()) {
                worker.destroyForcibly();
                worker.waitFor(5, TimeUnit.SECONDS);
            }
        }
        verifyDeniedPeer(java, simulation, health);
        verifyPeerAddressNormalization();
        System.out.println("PASS: Monitored legacy and framed sessions, denied peers and listener cleanup");
    }

    private static void verifyPeerAddressNormalization() throws Exception {
        var ipv4 = InetAddress.getByName("127.0.0.1");
        try (var worker = WorkerSessionDeadlineChecks.start(ipv4, 4000, 0, 1,
                "-Dcybershield.allowedPeers=::ffff:127.0.0.1")) {
            WorkerSessionDeadlineChecks.verifyHealthySession(worker);
            worker.await(0);
        }
        System.out.println("PASS: IPv4-mapped literal authorizes the same IPv4 loopback peer.");

        var ipv6 = InetAddress.getByName("::1");
        try (var probe = new ServerSocket(0, 1, ipv6)) {
            // Establish local IPv6 availability before running the integration check.
        } catch (SocketException unsupported) {
            System.out.println("SKIP: IPv6 loopback is unavailable: " + unsupported.getMessage());
            return;
        }
        try (var worker = WorkerSessionDeadlineChecks.start(ipv6, 4000, 0, 1,
                "-Dcybershield.allowedPeers=0:0:0:0:0:0:0:1")) {
            WorkerSessionDeadlineChecks.verifyHealthySession(worker);
            worker.await(0);
        }
        System.out.println("PASS: Expanded IPv6 allowlist literal matches the real IPv6 loopback peer.");
    }
}
