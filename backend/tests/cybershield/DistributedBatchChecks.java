package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

public final class DistributedBatchChecks {
    private static final DistributedBatch.Options OPTIONS = new DistributedBatch.Options(1000, 2000, 1);

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void expectInvalid(Runnable build, String description) {
        try {
            build.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted invalid configuration: " + description);
    }

    private static void testConfiguration() {
        new DistributedBatch.Options(1, 1, 0);
        new DistributedBatch.Options(1, 1, 5);
        expectInvalid(() -> new DistributedBatch.Options(0, 1, 0), "zero connect timeout");
        expectInvalid(() -> new DistributedBatch.Options(1, -1, 0), "negative read timeout");
        expectInvalid(() -> new DistributedBatch.Options(1, 1, -1), "negative reassignments");
        expectInvalid(() -> new DistributedBatch.Options(1, 1, 6), "above reassignment limit");

        new DistributedBatch.Task(3, 0, NetworkFactory.NO_DEFENCE);
        new DistributedBatch.Task(1000, 1000, NetworkFactory.PROTECTION);
        expectInvalid(() -> new DistributedBatch.Task(2, 0, 0), "below minimum computers");
        expectInvalid(() -> new DistributedBatch.Task(1001, 0, 0), "above maximum computers");
        expectInvalid(() -> new DistributedBatch.Task(3, -1, 0), "negative steps");
        expectInvalid(() -> new DistributedBatch.Task(3, 1001, 0), "above maximum steps");
        expectInvalid(() -> new DistributedBatch.Task(3, 0, -1), "below minimum scenario");
        expectInvalid(() -> new DistributedBatch.Task(3, 0, 3), "above maximum scenario");
    }

    private static void testEndpointValidation() {
        InetAddress address = InetAddress.getLoopbackAddress();
        InetSocketAddress first = new InetSocketAddress(address, 1);
        InetSocketAddress last = new InetSocketAddress(address, 65535);
        new DistributedBatch.Request(List.of(), List.of(first, last), OPTIONS);
        expectInvalid(() -> new DistributedBatch.Request(List.of(), List.of(), OPTIONS), "no endpoints");
        expectInvalid(() -> new DistributedBatch.Request(List.of(), List.of(first, first), OPTIONS),
                "duplicate endpoints");
        var unresolved = InetSocketAddress.createUnresolved("worker.invalid", 5000);
        expectInvalid(() -> new DistributedBatch.Request(List.of(), List.of(unresolved), OPTIONS),
                "unresolved endpoint");
        var zeroPort = new InetSocketAddress(address, 0);
        expectInvalid(() -> new DistributedBatch.Request(List.of(), List.of(zeroPort), OPTIONS), "port zero");

        var endpoints = IntStream.rangeClosed(1, 65)
                .mapToObj(port -> new InetSocketAddress(address, port)).toList();
        new DistributedBatch.Request(List.of(), endpoints.subList(0, 64), OPTIONS);
        expectInvalid(() -> new DistributedBatch.Request(List.of(), endpoints, OPTIONS), "above endpoint limit");
    }

    private static final class Worker implements AutoCloseable {
        private final ServerSocket server;
        private final FutureTask<Void> sessions;

        Worker(int count, CountDownLatch release, boolean disconnect, boolean invalid) throws Exception {
            server = new ServerSocket(0, 8, InetAddress.getLoopbackAddress());
            server.setSoTimeout(5000);
            sessions = new FutureTask<>(() -> {
                for (int session = 0; session < count; session++) {
                    try (Socket connection = server.accept()) {
                        connection.setSoTimeout(5000);
                        DataInputStream input = new DataInputStream(connection.getInputStream());
                        check(input.readInt() == 1 && input.readInt() == 1, "Invalid wire task ID");
                        int size = input.readInt();
                        int steps = input.readInt();
                        int scenario = input.readInt();
                        check(release.await(5, TimeUnit.SECONDS), "Worker fixture did not receive a release");
                        if (!disconnect) {
                            ScenarioTask task = new ScenarioTask(NetworkFactory.createChainScenario(size, scenario), steps);
                            task.run();
                            DataOutputStream output = new DataOutputStream(connection.getOutputStream());
                            output.writeInt(1);
                            output.writeInt(invalid ? 0 : task.getCompromisedCount());
                            output.flush();
                        }
                    }
                }
                return null;
            });
            Thread thread = new Thread(sessions, "batch-fixture");
            thread.setDaemon(true);
            thread.start();
        }

        InetSocketAddress endpoint() {
            return (InetSocketAddress) server.getLocalSocketAddress();
        }

        void verify() throws Exception {
            sessions.get(6, TimeUnit.SECONDS);
        }

        @Override
        public void close() throws Exception {
            server.close();
        }
    }

    private static void testDynamicAllocation(List<DistributedBatch.Task> tasks) throws Exception {
        CountDownLatch releaseSlow = new CountDownLatch(1);
        CountDownLatch ready = new CountDownLatch(0);
        try (Worker slow = new Worker(1, releaseSlow, false, false);
                Worker fast = new Worker(3, ready, false, false)) {
            List<Integer> progress = new ArrayList<>();
            List<DistributedBatch.Task> submittedTasks = new ArrayList<>(tasks);
            List<InetSocketAddress> endpoints = new ArrayList<>(List.of(slow.endpoint(), fast.endpoint()));
            var request = new DistributedBatch.Request(submittedTasks, endpoints, OPTIONS);
            submittedTasks.clear();
            endpoints.clear();
            var report = DistributedBatch.run(request, result -> {
                progress.add(result.taskId());
                if (result.taskId() == 4) {
                    releaseSlow.countDown();
                }
            });
            check(progress.equals(List.of(2, 3, 4, 1)), "Unexpected arrival order: " + progress);
            check(report.results().stream().map(DistributedBatch.Result::taskId).toList().equals(List.of(1, 2, 3, 4)),
                    "Results must retain input order");
            check(report.results().stream().map(DistributedBatch.Result::compromisedCount).toList()
                    .equals(List.of(100, 1, 2, 1)), "Wrong simulation totals");
            check(report.results().stream().map(DistributedBatch.Result::compromisedCount).toList()
                    .equals(tasks.stream().map(DistributedBatch.Task::sequentialTotal).toList()),
                    "Distributed totals disagree with the sequential reference");
            check(report.workers().get(0).completed() == 1 && report.workers().get(1).completed() == 3,
                    "Wrong worker allocation");
            check(report.completedTaskSpread() == 2, "Incorrect dynamic worker task spread");
            check(report.attempts().stream().allMatch(attempt -> {
                var timing = attempt.timing();
                return timing != null && timing.connectNanos() >= 0 && timing.requestWriteNanos() >= 0
                        && timing.responseReadNanos() >= 0 && attempt.elapsedNanos()
                        >= timing.connectNanos() + timing.requestWriteNanos() + timing.responseReadNanos();
            }), "TCP exchange timing must fit inside each request");
            slow.verify();
            fast.verify();
        } finally {
            releaseSlow.countDown();
        }
    }

    private static void testExpectedTotals() {
        for (int size : List.of(3, 4, 5, 8)) {
            for (int steps : List.of(0, 1, size / 2 - 1, size / 2, size + 1)) {
                for (int scenario = NetworkFactory.NO_DEFENCE; scenario <= NetworkFactory.PROTECTION; scenario++) {
                    var task = new DistributedBatch.Task(size, steps, scenario);
                    check(task.expectedTotal() == task.sequentialTotal(),
                            "Expected total disagrees with the sequential reference for " + task);
                }
            }
        }
    }

    private static void testStaticAllocation(List<DistributedBatch.Task> tasks,
            DistributedBatch.Scheduling policy, int... expectedWorker) throws Exception {
        CountDownLatch ready = new CountDownLatch(0);
        int firstCount = (int) IntStream.of(expectedWorker).filter(index -> index == 0).count();
        int secondCount = tasks.size() - firstCount;
        try (Worker first = new Worker(firstCount, ready, false, false);
                Worker second = new Worker(secondCount, ready, false, false)) {
            var endpoints = List.of(first.endpoint(), second.endpoint());
            var request = new DistributedBatch.Request(tasks, endpoints, OPTIONS);
            var report = DistributedBatch.run(request, policy, result -> {});
            checkTaskIds(report, tasks.size());
            check(report.results().stream().map(DistributedBatch.Result::endpoint).toList()
                    .equals(IntStream.of(expectedWorker).mapToObj(endpoints::get).toList()),
                    "Unexpected endpoint assignment under " + policy);
            check(report.results().stream().map(DistributedBatch.Result::compromisedCount).toList()
                    .equals(tasks.stream().map(DistributedBatch.Task::sequentialTotal).toList()),
                    "Unexpected simulation totals under " + policy);
            check(report.completedTaskSpread() == Math.abs(firstCount - secondCount),
                    "Unexpected static worker task spread under " + policy);
            if (secondCount == 0) {
                var idle = report.workers().get(1);
                check(idle.attempts() == 0 && idle.lastStatus() == null, "Idle endpoint received a request under " + policy);
            }
            first.verify();
            second.verify();
        }
    }

    private static void testRefusedWorker(List<DistributedBatch.Task> tasks, boolean unavailableFirst)
            throws Exception {
        try (Socket reserved = new Socket(); Worker healthy = new Worker(2, new CountDownLatch(0), false, false)) {
            reserved.bind(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0));
            var refused = (InetSocketAddress) reserved.getLocalSocketAddress();
            var endpoints = unavailableFirst ? List.of(refused, healthy.endpoint()) : List.of(healthy.endpoint(), refused);
            var request = new DistributedBatch.Request(tasks, endpoints, OPTIONS);
            var report = DistributedBatch.run(request, DistributedBatch.Scheduling.ROUND_ROBIN, ignored -> {});
            var recovered = report.results().get(unavailableFirst ? 0 : 1);
            check(recovered.status() == DistributedBatch.Status.COMPLETED && recovered.endpoint().equals(healthy.endpoint()),
                    "Task assigned to the unavailable endpoint was not recovered.");
            check(report.results().stream().map(DistributedBatch.Result::compromisedCount).toList()
                    .equals(tasks.stream().map(DistributedBatch.Task::sequentialTotal).toList()),
                    "Refused connection changed completed results.");
            check(report.attempts().stream().anyMatch(attempt -> attempt.outcome().endpoint().equals(refused)
                    && attempt.outcome().failureKind() == DistributedBatch.FailureKind.CONNECTION_REFUSED),
                    "Attempt history did not retain the refused connection.");
            healthy.verify();
        }
    }

    private static void testReassignment(DistributedBatch.Task task) throws Exception {
        CountDownLatch ready = new CountDownLatch(0);
        try (Worker lost = new Worker(1, ready, true, false);
                Worker healthy = new Worker(1, ready, false, false)) {
            var report = DistributedBatch.run(List.of(task), List.of(lost.endpoint(), healthy.endpoint()),
                    OPTIONS, result -> {});
            var result = report.results().get(0);
            check(result.status() == DistributedBatch.Status.COMPLETED && result.attempts() == 2
                    && result.endpoint().equals(healthy.endpoint()), "Task was not reassigned");
            check(report.workers().get(0).lastStatus() == DistributedBatch.Status.TRANSPORT_FAILURE,
                    "Disconnected endpoint was not recorded");
            check(report.workers().get(0).availability() == DistributedBatch.Availability.UNAVAILABLE
                    && report.workers().get(0).lastSuccessfulRequest() == null,
                    "A failed endpoint must preserve its observed availability");
            check(report.workers().get(1).availability() == DistributedBatch.Availability.AVAILABLE
                    && report.workers().get(1).lastSuccessfulRequest() != null,
                    "A worker with a verified response must keep its last successful request time");
            check(report.recoveredTasks() == 1 && report.retryAttempts() == 1
                    && report.attempts().get(0).outcome().endpoint().equals(lost.endpoint())
                    && report.attempts().get(0).outcome().failureKind() == DistributedBatch.FailureKind.CONNECTION_CLOSED,
                    "Retry history must retain the first failure after successful reassignment");
            lost.verify();
            healthy.verify();
        }
    }

    private static void checkTaskIds(DistributedBatch.Report report, int taskCount) {
        check(report.results().stream().map(DistributedBatch.Result::taskId).toList()
                .equals(IntStream.rangeClosed(1, taskCount).boxed().toList()), "Allocation changed input task IDs.");
    }

    private static void testWeightedAllocation(List<DistributedBatch.Task> tasks) throws Exception {
        CountDownLatch ready = new CountDownLatch(0);
        try (Worker fast = new Worker(3, ready, false, false);
                Worker slow = new Worker(1, ready, false, false)) {
            var workers = List.of(new DistributedBatch.WorkerCapacity(fast.endpoint(), 2),
                    new DistributedBatch.WorkerCapacity(slow.endpoint(), 1));
            var report = DistributedBatch.runWeighted(tasks, workers, OPTIONS, result -> {});
            checkTaskIds(report, tasks.size());
            check(report.results().stream().map(DistributedBatch.Result::endpoint).toList()
                    .equals(List.of(fast.endpoint(), fast.endpoint(), fast.endpoint(), slow.endpoint())),
                    "Weighted allocation did not assign the remainder to the strongest worker");
            check(report.results().stream().map(DistributedBatch.Result::compromisedCount).toList()
                    .equals(tasks.stream().map(DistributedBatch.Task::sequentialTotal).toList()),
                    "Weighted allocation changed simulation totals");
            fast.verify();
            slow.verify();
        }
    }

    private static void testStaticRecovery(List<DistributedBatch.Task> tasks) throws Exception {
        CountDownLatch ready = new CountDownLatch(0);
        try (Worker lost = new Worker(1, ready, true, false);
                Worker healthy = new Worker(3, ready, false, false)) {
            var request = new DistributedBatch.Request(tasks, List.of(lost.endpoint(), healthy.endpoint()),
                    new DistributedBatch.Options(1000, 2000, 0));
            List<Integer> callbacks = new ArrayList<>();
            var report = DistributedBatch.run(request, DistributedBatch.Scheduling.CONTIGUOUS,
                    result -> callbacks.add(result.taskId()));
            var failed = report.results().get(0);
            check(failed.status() == DistributedBatch.Status.TRANSPORT_FAILURE && failed.attempts() == 1,
                    "A started task must respect the disabled retry setting");
            var recovered = report.results().get(1);
            check(recovered.status() == DistributedBatch.Status.COMPLETED && recovered.attempts() == 1
                    && recovered.endpoint().equals(healthy.endpoint()), "An unstarted task must move without a retry");
            check(report.workers().get(1).completed() == 3, "The healthy worker did not finish all available tasks");
            check(callbacks.stream().sorted().toList().equals(List.of(1, 2, 3, 4)),
                    "Each task must produce one terminal callback");
            lost.verify();
            healthy.verify();
        }
    }

    private static void testTerminalStates(List<DistributedBatch.Task> tasks) throws Exception {
        CountDownLatch ready = new CountDownLatch(0);
        try (Worker invalid = new Worker(1, ready, false, true)) {
            var report = DistributedBatch.run(tasks, List.of(invalid.endpoint()), OPTIONS, result -> {});
            check(report.results().get(0).status() == DistributedBatch.Status.INVALID_RESPONSE,
                    "Wrong in-range response was accepted");
            check(report.results().get(0).failureKind() == DistributedBatch.FailureKind.RESULT_MISMATCH,
                    "Wrong total must be classified as a result mismatch");
            check(report.results().subList(1, tasks.size()).stream()
                    .allMatch(result -> result.status() == DistributedBatch.Status.NO_WORKER),
                    "Unassigned tasks were not accounted for");
            invalid.verify();
        }
        try (Worker lost = new Worker(1, ready, true, false)) {
            var report = DistributedBatch.run(tasks, List.of(lost.endpoint()), OPTIONS, result -> {});
            check(report.results().get(0).status() == DistributedBatch.Status.TRANSPORT_FAILURE
                    && report.results().get(0).attempts() == 1, "Exhausted task lost its failure details");
            check(report.results().get(0).failureKind() == DistributedBatch.FailureKind.CONNECTION_CLOSED,
                    "Closed connection must keep its failure classification");
            lost.verify();
        }
    }

    private static void testInterruption(DistributedBatch.Task task) throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(5000);
            var endpoint = (InetSocketAddress) server.getLocalSocketAddress();
            FutureTask<Void> batch = new FutureTask<>(() -> {
                try {
                    DistributedBatch.run(List.of(task), List.of(endpoint),
                            new DistributedBatch.Options(1000, 30000, 0), result -> {});
                    throw new AssertionError("Interrupted batch returned normally");
                } catch (InterruptedException expected) {
                    return null;
                }
            });
            Thread coordinator = new Thread(batch, "interrupted-batch");
            coordinator.start();
            try (Socket connection = server.accept()) {
                connection.setSoTimeout(5000);
                DataInputStream request = new DataInputStream(connection.getInputStream());
                for (int field = 0; field < 5; field++) {
                    request.readInt();
                }
                coordinator.interrupt();
                check(request.read() == -1, "Cancelling did not close the worker connection");
                batch.get(5, TimeUnit.SECONDS);
            } finally {
                coordinator.interrupt();
            }
        }
    }

    public static void main(String[] args) throws Exception {
        testConfiguration();
        System.out.println("PASS: Execution options and task configuration bounds");
        testEndpointValidation();
        expectInvalid(() -> new DistributedBatch.WorkerCapacity(
                new InetSocketAddress(InetAddress.getLoopbackAddress(), 5000), 0), "zero worker capacity");
        System.out.println("PASS: Resolved worker endpoint validation and limits");
        List<DistributedBatch.Task> tasks = List.of(new DistributedBatch.Task(100, 99, 0),
                new DistributedBatch.Task(3, 0, 1), new DistributedBatch.Task(5, 10, 2),
                new DistributedBatch.Task(1000, 0, 0));
        check(tasks.stream().map(DistributedBatch.Task::sequentialTotal).toList().equals(List.of(100, 1, 2, 1)),
                "Wrong sequential reference totals");
        check(tasks.get(0).sequentialTotal() == 100, "Repeating the reference changed the result");
        System.out.println("PASS: Sequential references agree with known chain totals");
        testExpectedTotals();
        System.out.println("PASS: Expected totals match the simulator at propagation and protection boundaries");
        testDynamicAllocation(tasks);
        System.out.println("PASS: Dynamic allocation, progress and input-ordered results");
        testStaticAllocation(tasks, DistributedBatch.Scheduling.CONTIGUOUS, 0, 0, 1, 1);
        testStaticAllocation(tasks, DistributedBatch.Scheduling.ROUND_ROBIN, 0, 1, 0, 1);
        testStaticAllocation(tasks.subList(0, 3), DistributedBatch.Scheduling.CONTIGUOUS, 0, 0, 1);
        testStaticAllocation(tasks.subList(0, 3), DistributedBatch.Scheduling.ROUND_ROBIN, 0, 1, 0);
        testStaticAllocation(tasks.subList(0, 1), DistributedBatch.Scheduling.CONTIGUOUS, 0);
        testStaticAllocation(tasks.subList(0, 1), DistributedBatch.Scheduling.ROUND_ROBIN, 0);
        System.out.println("PASS: Static contiguous and round-robin policies preserve totals and assigned endpoints");
        testWeightedAllocation(tasks);
        System.out.println("PASS: Weighted capacity allocation preserves totals");
        testStaticRecovery(tasks);
        System.out.println("PASS: Static scheduling recovers unstarted tasks without charging a retry");
        testRefusedWorker(tasks.subList(0, 2), true);
        testRefusedWorker(tasks.subList(0, 2), false);
        testReassignment(tasks.get(0));
        System.out.println("PASS: Lost worker request reassigned to a healthy endpoint");
        testTerminalStates(tasks);
        System.out.println("PASS: Invalid results, exhausted workers and accounting");
        testInterruption(tasks.get(0));
        System.out.println("PASS: Interruption closes in-flight connections");
    }
}
