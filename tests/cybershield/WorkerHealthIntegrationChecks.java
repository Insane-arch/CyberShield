package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

public final class WorkerHealthIntegrationChecks {
    private static void awaitHealth(InetSocketAddress endpoint, WorkerHealth.State expected) throws Exception {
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
        Process worker = new ProcessBuilder(java, "-cp", System.getProperty("java.class.path"),
                "cybershield.WorkerServer", loopback.getHostAddress(), String.valueOf(simulation.getPort()),
                "5000", "1", String.valueOf(health.getPort())).redirectErrorStream(true).start();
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
            if (!worker.waitFor(5, TimeUnit.SECONDS) || worker.exitValue() != 0) {
                throw new AssertionError("Single-session worker did not exit successfully.");
            }
            String output = new String(worker.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            if (!output.contains("Accepted sessions   : 1") || !output.contains("Successful sessions : 1")) {
                throw new AssertionError("Health checks changed simulation accounting.\n" + output);
            }
            awaitHealth(health, WorkerHealth.State.UNREACHABLE);
        } finally {
            if (worker.isAlive()) {
                worker.destroyForcibly();
                worker.waitFor(5, TimeUnit.SECONDS);
            }
        }
        System.out.println("PASS: A monitored worker preserves its simulation session and closes its health port");
    }
}
