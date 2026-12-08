package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class WorkerBatchChecks {
    private enum Reply { HEALTHY, LOST_SECOND, WRONG_SECOND }

    private static final class Worker implements AutoCloseable {
        final ServerSocket server = new ServerSocket(0, 4, InetAddress.getLoopbackAddress());
        final FutureTask<Void> completed;

        Worker(Reply reply, int... sessions) throws Exception {
            server.setSoTimeout(3000);
            completed = new FutureTask<>(() -> {
                for (int expected : sessions) {
                    try (Socket socket = server.accept()) {
                        socket.setSoTimeout(3000);
                        var input = new DataInputStream(socket.getInputStream());
                        var output = new DataOutputStream(socket.getOutputStream());
                        check(input.readInt() == expected, "Wrong number of tasks on the connection");
                        for (int id = 1; id <= expected; id++) {
                            var message = WorkerTaskMessage.readFrom(input, id);
                            int total = message.task().sequentialTotal();
                            if (id == 2 && reply == Reply.LOST_SECOND) {
                                break;
                            }
                            int returned = id == 2 && reply == Reply.WRONG_SECOND ? id + 1 : id;
                            new WorkerResponse(returned, total).writeTo(output);
                            output.flush();
                            if (returned != id) {
                                check(input.read() == -1, "Sent another task after invalid response");
                                break;
                            }
                        }
                    }
                }
                return null;
            });
            var thread = new Thread(completed, "multi-task-worker-fixture");
            thread.setDaemon(true);
            thread.start();
        }

        InetSocketAddress endpoint() {
            return (InetSocketAddress) server.getLocalSocketAddress();
        }

        void verify() throws Exception {
            completed.get(5, TimeUnit.SECONDS);
        }

        @Override
        public void close() throws java.io.IOException {
            server.close();
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void verifyPrefix(Reply reply, int retries, int remaining) throws Exception {
        var tasks = DistributedBatch.chainWorkload(20, 19, 6);
        try (Worker first = new Worker(reply, 3); Worker second = new Worker(Reply.HEALTHY, 3, remaining)) {
            var request = new DistributedBatch.Request(tasks, List.of(first.endpoint(), second.endpoint()),
                    new DistributedBatch.Options(1000, 1500, retries, 3));
            var callbacks = new ArrayList<Integer>();
            var report = DistributedBatch.run(request, result -> callbacks.add(result.taskId()));
            var results = report.results();
            check(results.get(0).status() == DistributedBatch.Status.COMPLETED
                    && results.get(0).attempts() == 1 && results.get(0).endpoint().equals(first.endpoint()),
                    "Completed prefix was lost or replayed");
            var secondTask = results.get(1);
            if (remaining == 2) {
                check(secondTask.status() == DistributedBatch.Status.COMPLETED && secondTask.attempts() == 2,
                        "Ambiguous task should be recovered with one retry");
            } else {
                check(secondTask.status() != DistributedBatch.Status.COMPLETED && secondTask.attempts() == 1,
                        "No retry should be charged for a terminal response");
            }
            check(results.get(2).status() == DistributedBatch.Status.COMPLETED && results.get(2).attempts() == 1,
                    "Unsent suffix must move without charging a retry");
            check(report.attempts().stream().anyMatch(attempt -> attempt.outcome().taskId() == 2
                    && attempt.possiblyExecuted()) == (reply == Reply.LOST_SECOND), "Incorrect ambiguity tracking");
            check(report.establishedConnections() == 3 && report.connections().stream()
                    .anyMatch(connection -> connection.endpoint().equals(first.endpoint())
                            && connection.selectedTasks() == 3 && connection.attemptedTasks() == 2
                            && connection.completedTasks() == 1), "Wrong connection or partial-session counters");
            check(callbacks.stream().sorted().toList().equals(List.of(1, 2, 3, 4, 5, 6)),
                    "Expected one terminal callback per task");
            check(results.stream().map(DistributedBatch.Result::taskId).toList().equals(List.of(1, 2, 3, 4, 5, 6)),
                    "Results must retain workload order");
            for (var result : results) {
                if (result.status() == DistributedBatch.Status.COMPLETED) {
                    check(result.compromisedCount() == tasks.get(result.taskId() - 1).sequentialTotal(),
                            "Incorrect simulation total");
                }
            }
            first.verify();
            second.verify();
        }
    }

    private static void verifyCancellation() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(3000);
            var request = new DistributedBatch.Request(DistributedBatch.chainWorkload(20, 19, 3),
                    List.of((InetSocketAddress) server.getLocalSocketAddress()),
                    new DistributedBatch.Options(1000, 10000, 1, 3));
            var cancelled = new FutureTask<Boolean>(() -> {
                try {
                    DistributedBatch.run(request, result -> {});
                    return false;
                } catch (InterruptedException expected) {
                    return true;
                }
            });
            var thread = new Thread(cancelled, "batch-cancellation-fixture");
            thread.setDaemon(true);
            thread.start();
            try (Socket socket = server.accept()) {
                socket.setSoTimeout(3000);
                var input = new DataInputStream(socket.getInputStream());
                var output = new DataOutputStream(socket.getOutputStream());
                check(input.readInt() == 3, "Expected a three-task session");
                var first = WorkerTaskMessage.readFrom(input, 1);
                new WorkerResponse(1, first.task().sequentialTotal()).writeTo(output);
                output.flush();
                WorkerTaskMessage.readFrom(input, 2);
                thread.interrupt();
                check(cancelled.get(3, TimeUnit.SECONDS) && input.read() == -1,
                        "Cancellation must close the in-flight session before the next task");
            } finally {
                thread.interrupt();
            }
        }
    }

    public static void main(String[] args) throws Exception {
        for (int size : new int[] {0, 101}) {
            try {
                new DistributedBatch.Options(1000, 1500, 0, size);
                throw new AssertionError("Accepted invalid connection batch size");
            } catch (IllegalArgumentException expected) {
                // The scheduler and worker share the same task count bounds.
            }
        }
        verifyPrefix(Reply.LOST_SECOND, 1, 2);
        verifyPrefix(Reply.LOST_SECOND, 0, 1);
        verifyPrefix(Reply.WRONG_SECOND, 5, 1);
        verifyCancellation();
        System.out.println("PASS: Multi-task prefixes, lost replies, retry limits and invalid response handling");
    }
}
