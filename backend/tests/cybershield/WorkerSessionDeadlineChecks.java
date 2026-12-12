package cybershield;

import java.io.DataOutputStream;
import java.io.DataInputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

public final class WorkerSessionDeadlineChecks {
    public static void main(String[] args) throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        verifyTimeout(loopback, 4000, 300, "Absolute worker session deadline exceeded", "EXPIRED");
        verifyTimeout(loopback, 300, 4000, "Worker read timeout exceeded", "IDLE_TIMEOUT");
        verifyEarlyDisconnect(loopback);
        verifyInvalidSession(loopback);
        verifyVersionRejection(loopback);
        verifySerialAdmission(loopback);
        try (var worker = start(loopback, 4000, 1000, 2, "-Dcybershield.connectionBacklog=3")) {
            verifyHealthySession(worker);
            Thread.sleep(1200);
            verifyHealthySession(worker);
            String output = worker.await(0);
            check(output.contains("Successful sessions : 2") && output.contains("CS_WORKER_SESSION_V1 2 COMPLETED 3")
                    && output.contains("CS_WORKER_SESSIONS_V1 accepted=2 completed=2 denied=0 expired=0"),
                    "Healthy sessions did not report consistent completion counts");
            check(output.contains("CS_WORKER_ADMISSION_V1 active=1 requested_backlog=3 session_limit=2")
                    && output.contains("CS_WORKER_ADMISSION_CLOSED_V1 accepted=2 reason=SESSION_LIMIT"),
                    "Admission limits or closure were omitted");
        }
        System.out.println("PASS: Absolute and idle deadlines, scoped socket closure and timer reset.");
    }

    private static void verifyTimeout(InetAddress loopback, int idleMs, int sessionMs, String diagnostic, String outcome)
            throws Exception {
        try (var worker = start(loopback, idleMs, sessionMs, 1); var client = new Socket()) {
            client.connect(worker.simulation(), 1000);
            client.setSoTimeout(3000);
            check(client.getInputStream().read() == -1, "Timed-out simulation socket stayed open");
            String output = worker.await(1);
            check(output.contains(diagnostic) && output.contains("CS_WORKER_SESSION_V1 1 ACCEPTED 0")
                    && output.contains("CS_WORKER_SESSION_V1 1 " + outcome + " 0"),
                    "Wrong worker timeout diagnostic:\n" + output);
        }
    }

    private static void verifyEarlyDisconnect(InetAddress loopback) throws Exception {
        try (var worker = start(loopback, 4000, 0, 1); var client = new Socket()) {
            client.connect(worker.simulation(), 1000);
            var output = new DataOutputStream(client.getOutputStream());
            output.writeInt(1);
            output.writeInt(1);
            output.flush();
            client.shutdownOutput();
            String report = worker.await(1);
            check(report.contains("Protocol violation TRUNCATED")
                    && report.contains("CS_WORKER_SESSION_V1 1 INVALID 0"),
                    "Worker did not report an incomplete task after the client disconnected.");
        }
    }

    private static void verifyInvalidSession(InetAddress loopback) throws Exception {
        try (var worker = start(loopback, 4000, 1000, 2); var client = new Socket()) {
            client.connect(worker.simulation(), 1000);
            client.setSoTimeout(3000);
            var output = new DataOutputStream(client.getOutputStream());
            output.writeInt(0);
            output.flush();
            check(client.getInputStream().read() == -1, "Worker kept the malformed session open.");
            verifyHealthySession(worker);
            String report = worker.await(1);
            check(report.contains("CS_WORKER_SESSION_V1 1 INVALID 0")
                    && report.contains("CS_WORKER_SESSION_V1 2 COMPLETED 3"),
                    "Worker did not recover after a malformed session.");
        }
    }

    private static void verifyVersionRejection(InetAddress loopback) throws Exception {
        try (var worker = start(loopback, 4000, 1000, 1); var client = new Socket()) {
            client.connect(worker.simulation(), 1000);
            client.setSoTimeout(3000);
            var output = new DataOutputStream(client.getOutputStream());
            output.writeInt(WorkerProtocol.MAGIC);
            output.writeInt(WorkerProtocol.VERSION + 1);
            output.writeInt(WorkerProtocol.FIXED_LENGTH_FRAMES);
            output.writeInt(1);
            output.flush();
            var input = new DataInputStream(client.getInputStream());
            check(input.readInt() == WorkerProtocol.MAGIC
                    && input.readInt() == WorkerProtocol.Problem.UNSUPPORTED_VERSION.code
                    && input.readInt() == WorkerProtocol.VERSION
                    && input.readInt() == WorkerProtocol.FIXED_LENGTH_FRAMES
                    && input.read() == -1, "Worker did not explicitly reject an unsupported framed version");
            check(worker.await(1).contains("CS_WORKER_SESSION_V1 1 INVALID 0"),
                    "Worker counted a rejected negotiation as successful");
        }
    }

    private static void verifySerialAdmission(InetAddress loopback) throws Exception {
        try (var worker = start(loopback, 5000, 5000, 2, "-Dcybershield.connectionBacklog=1");
                var first = new Socket(); var queued = new Socket()) {
            first.connect(worker.simulation(), 1000);
            first.setSoTimeout(3000);
            var firstOutput = new DataOutputStream(first.getOutputStream());
            firstOutput.writeInt(1);
            firstOutput.flush();
            WorkerHealthIntegrationChecks.awaitHealth(worker.health(), WorkerHealth.State.BUSY);

            queued.connect(worker.simulation(), 1000);
            queued.setSoTimeout(250);
            var queuedOutput = new DataOutputStream(queued.getOutputStream());
            queuedOutput.writeInt(1);
            var task = new WorkerTaskMessage(1, new DistributedBatch.Task(8, 7, 0));
            task.writeTo(queuedOutput);
            queuedOutput.flush();
            var queuedInput = new DataInputStream(queued.getInputStream());
            try {
                queuedInput.read();
                throw new AssertionError("A queued simulation session responded before the active one finished");
            } catch (SocketTimeoutException expected) {
                // The current session still owns the only admitted simulation slot.
            }

            task.writeTo(firstOutput);
            firstOutput.flush();
            check(WorkerResponse.readFrom(new DataInputStream(first.getInputStream()), 1, 8).compromisedCount() == 8,
                    "The active session did not finish correctly");
            queued.setSoTimeout(3000);
            check(WorkerResponse.readFrom(queuedInput, 1, 8).compromisedCount() == 8,
                    "Queued session did not run after the active slot was released");
            String output = worker.await(0);
            check(output.indexOf("CS_WORKER_SESSION_V1 1 COMPLETED 1") < output.indexOf("CS_WORKER_SESSION_V1 2 ACCEPTED 0")
                    && output.contains("CS_WORKER_ADMISSION_CLOSED_V1 accepted=2 reason=SESSION_LIMIT"),
                    "Admission events do not describe serial handling and shutdown");
            WorkerHealthIntegrationChecks.awaitHealth(worker.health(), WorkerHealth.State.UNREACHABLE);
            try (var probe = new Socket()) {
                probe.connect(worker.simulation(), 1000);
                throw new AssertionError("Simulation listener survived worker shutdown.");
            } catch (java.net.ConnectException expected) {
                // Both listeners are closed after the worker exhausts its session budget.
            }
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
