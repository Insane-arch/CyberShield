package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class WorkerMonitorChecks {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void verifyIndependentWorkers(InetAddress loopback) throws Exception {
        try (var first = WorkerSessionDeadlineChecks.start(loopback, 4000, 0, 1);
                var second = WorkerSessionDeadlineChecks.start(loopback, 4000, 0, 1);
                var client = new Socket()) {
            client.connect(second.simulation(), 1000);
            WorkerHealthIntegrationChecks.awaitHealth(second.health(), WorkerHealth.State.BUSY);
            var monitor = new WorkerMonitor(List.of(new WorkerMonitor.Worker(first.simulation(), first.health()),
                    new WorkerMonitor.Worker(second.simulation(), second.health())), 500);
            var report = monitor.refresh();
            check(report.respondingWorkers() == 2, "Expected two responding workers.");
            check(report.workers().get(0).observation().state() == WorkerHealth.State.READY
                    && report.workers().get(1).observation().state() == WorkerHealth.State.BUSY,
                    "Monitor did not preserve independent worker states.");
        }
    }

    public static void main(String[] args) throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        try (ServerSocket health = new ServerSocket(0, 1, loopback);
                ServerSocket simulation = new ServerSocket(0, 1, loopback)) {
            health.setSoTimeout(3000);
            var fixture = new FutureTask<Void>(() -> {
                for (int reply : new int[] {-1, 1, 0, 0, 2}) {
                    try (Socket socket = health.accept()) {
                        socket.setSoTimeout(3000);
                        var input = new DataInputStream(socket.getInputStream());
                        int magic = input.readInt();
                        int version = input.readInt();
                        if (reply == 0) {
                            check(input.read() == -1, "Health client failed to close after timing out");
                            continue;
                        }
                        var output = new DataOutputStream(socket.getOutputStream());
                        output.writeInt(magic);
                        output.writeInt(reply == -1 ? version + 1 : version);
                        if (reply != -1) {
                            output.writeInt(reply);
                        }
                        output.flush();
                    }
                }
                return null;
            });
            var thread = new Thread(fixture, "health-fixture");
            thread.setDaemon(true);
            thread.start();

            var worker = new WorkerMonitor.Worker((InetSocketAddress) simulation.getLocalSocketAddress(),
                    (InetSocketAddress) health.getLocalSocketAddress());
            var monitor = new WorkerMonitor(List.of(worker), 500);
            var invalid = monitor.refresh().workers().get(0);
            check(invalid.observation().state() == WorkerHealth.State.INVALID_RESPONSE && invalid.lastResponse() == null,
                    "Monitor accepted an incompatible version");
            var successful = monitor.refresh();
            check(successful.respondingWorkers() == 1 && successful.workers().get(0).recovered(),
                    "Monitor missed a recovered idle worker");
            Instant lastResponse = successful.workers().get(0).lastResponse();
            var timeout = monitor.refresh();
            check(timeout.unavailableWorkers() == 1 && timeout.workers().get(0).lastResponse().equals(lastResponse),
                    "Timeout must preserve the last successful response");
            var stillUnavailable = monitor.refresh().workers().get(0);
            check(stillUnavailable.observation().state() == WorkerHealth.State.UNREACHABLE
                    && !stillUnavailable.recovered() && lastResponse.equals(stillUnavailable.lastResponse()),
                    "Repeated timeout changed the worker's availability history.");
            var recovered = monitor.refresh().workers().get(0);
            check(recovered.observation().state() == WorkerHealth.State.BUSY && recovered.recovered(),
                    "Monitor missed recovery during an active simulation");
            fixture.get(3, TimeUnit.SECONDS);
        }
        verifyIndependentWorkers(loopback);
        System.out.println("PASS: Worker health version, timeout, recovery, and last-response history");
    }
}
