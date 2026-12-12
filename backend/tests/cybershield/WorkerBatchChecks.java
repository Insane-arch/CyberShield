package cybershield;

import cybershield.BatchDiagnostics.Type;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class WorkerBatchChecks {
    private enum Reply {
        HEALTHY, LOST_SECOND, WRONG_SECOND, WAIT_FOR_CANCELLATION,
        WRONG_RESULT_FRAME_TYPE, WRONG_RESULT_FRAME_LENGTH, TRUNCATED_RESULT_FRAME
    }

    private static final class Worker implements AutoCloseable {
        final ServerSocket server = new ServerSocket(0, 4, InetAddress.getLoopbackAddress());
        final FutureTask<Void> completed;

        Worker(Reply reply, int... sessions) throws Exception {
            this(reply, null, sessions);
        }

        Worker(Reply reply, CountDownLatch firstRequest, int... sessions) throws Exception {
            this(reply, WorkerProtocol.LEGACY, firstRequest, sessions);
        }

        Worker(Reply reply, WorkerProtocol protocol, CountDownLatch firstRequest, int... sessions) throws Exception {
            server.setSoTimeout(3000);
            completed = new FutureTask<>(() -> {
                for (int expected : sessions) {
                    try (Socket socket = server.accept()) {
                        socket.setSoTimeout(3000);
                        var input = new DataInputStream(socket.getInputStream());
                        var output = new DataOutputStream(socket.getOutputStream());
                        var greeting = WorkerProtocol.accept(input, output);
                        check(greeting.tasks() == expected && greeting.protocol() == protocol,
                                "Wrong task count or protocol on the connection");
                        for (int id = 1; id <= expected; id++) {
                            var message = protocol.readTask(input, id);
                            if (reply == Reply.WAIT_FOR_CANCELLATION) {
                                firstRequest.countDown();
                                check(input.read() == -1, "Interrupted task connection was not closed");
                                break;
                            }
                            if (firstRequest != null) {
                                check(firstRequest.await(3, TimeUnit.SECONDS), "The lower-ID worker did not receive its task");
                            }
                            int total = message.task().sequentialTotal();
                            if (writeMalformedResult(reply, output, id)) {
                                if (reply != Reply.TRUNCATED_RESULT_FRAME) {
                                    check(input.read() == -1, "Sent another task after malformed frame");
                                }
                                break;
                            }
                            if (id == 2 && reply == Reply.LOST_SECOND) {
                                break;
                            }
                            int returned = id == 2 && reply == Reply.WRONG_SECOND ? id + 1 : id;
                            protocol.writeResult(output, new WorkerResponse(returned, total));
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

    private static boolean writeMalformedResult(Reply reply, DataOutputStream output, int taskId) throws Exception {
        switch (reply) {
            case WRONG_RESULT_FRAME_TYPE -> output.writeInt(1);
            case WRONG_RESULT_FRAME_LENGTH -> {
                output.writeInt(2);
                output.writeInt(4);
            }
            case TRUNCATED_RESULT_FRAME -> {
                output.writeInt(2);
                output.writeInt(8);
                output.writeInt(taskId);
            }
            default -> {
                return false;
            }
        }
        output.flush();
        return true;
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
            var diagnostics = new BatchDiagnostics(100);
            var report = diagnostics.run(request, DistributedBatch.Scheduling.DYNAMIC,
                    result -> callbacks.add(result.taskId()));
            var snapshot = diagnostics.snapshot();
            var events = snapshot.events();
            check(snapshot.dropped() == 0 && events.getFirst().type() == BatchDiagnostics.Type.RUN_STARTED
                    && events.getLast().type() == BatchDiagnostics.Type.RUN_FINISHED, "Missing run lifecycle");
            check(snapshot.byWorker(2).stream().anyMatch(
                    event -> event.type() == BatchDiagnostics.Type.SESSION_FINISHED), "Missing worker session events");
            check(events.stream().filter(event -> event.type() == BatchDiagnostics.Type.TASK_FINISHED).count() == 6,
                    "Expected one terminal diagnostic event per task");
            check(events.stream().filter(event -> event.type() == BatchDiagnostics.Type.TASK_SELECTED)
                    .map(BatchDiagnostics.Event::taskId).distinct().count() == 6, "Missing task selection coverage");
            check(snapshot.byWorker(1).stream().filter(event -> event.type() == BatchDiagnostics.Type.TASK_DISPATCHED)
                    .map(BatchDiagnostics.Event::taskId).toList().equals(List.of(1, 2)),
                    "Task selection confused with flushed socket writes");
            check(snapshot.byWorker(1).stream().filter(event -> event.type() == BatchDiagnostics.Type.TASK_UNSENT_RETURNED)
                    .map(BatchDiagnostics.Event::taskId).toList().equals(List.of(3)),
                    "Trace did not distinguish the unsent suffix");
            check(snapshot.byWorker(1).stream().filter(event -> event.type() == BatchDiagnostics.Type.TASK_ATTEMPT_UNCERTAIN)
                    .map(BatchDiagnostics.Event::taskId).toList().equals(reply == Reply.LOST_SECOND ? List.of(2) : List.of()),
                    "Trace did not distinguish the possibly executed request");
            check(events.stream().filter(event -> event.type() == BatchDiagnostics.Type.RETRY_QUEUED).count()
                    == (remaining == 2 ? 1 : 0), "Retry event mismatch");
            check(events.stream().anyMatch(event -> event.type() == BatchDiagnostics.Type.TASK_REASSIGNED
                    && event.taskId() == 2 && event.worker() == 2) == (remaining == 2), "Reassignment event mismatch");
            verifyLifecycleOrder(events, reply, remaining == 2);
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

    private static void verifyLifecycleOrder(List<BatchDiagnostics.Event> events, Reply reply, boolean retried) {
        long previousNanos = 0;
        for (int index = 0; index < events.size(); index++) {
            var event = events.get(index);
            check(event.sequence() == index + 1 && event.elapsedNanos() >= previousNanos,
                    "Cross-thread diagnostics are out of sequence");
            previousNanos = event.elapsedNanos();
        }
        var attempted = events.stream().filter(event -> event.taskId() == 2 && event.attempt() > 0).toList();
        var expected = new ArrayList<>(List.of(Type.TASK_SELECTED, Type.TASK_WRITE_STARTED, Type.TASK_DISPATCHED));
        if (reply == Reply.LOST_SECOND) {
            expected.add(Type.TASK_ATTEMPT_UNCERTAIN);
        }
        if (retried) {
            expected.addAll(List.of(Type.RETRY_QUEUED, Type.TASK_SELECTED, Type.TASK_REASSIGNED,
                    Type.TASK_WRITE_STARTED, Type.TASK_DISPATCHED));
        }
        expected.add(Type.TASK_FINISHED);
        check(attempted.stream().map(BatchDiagnostics.Event::type).toList().equals(expected),
                "Wrong event order for the attempted request: " + attempted);
        check(attempted.stream().allMatch(event -> event.attempt() == event.worker()),
                "The first and second worker should own attempts 1 and 2 respectively for task 2");

        var returned = events.stream().filter(event -> event.taskId() == 3 && event.worker() == 1).toList();
        check(returned.stream().map(BatchDiagnostics.Event::type).toList()
                .equals(List.of(Type.TASK_SELECTED, Type.TASK_UNSENT_RETURNED))
                && returned.stream().allMatch(event -> event.attempt() == 1),
                "The unsent task must retain its uncharged first attempt");
    }

    private static void verifyCancellation() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            server.setSoTimeout(3000);
            var request = new DistributedBatch.Request(DistributedBatch.chainWorkload(20, 19, 3),
                    List.of((InetSocketAddress) server.getLocalSocketAddress()),
                    new DistributedBatch.Options(1000, 10000, 1, 3));
            var diagnostics = new BatchDiagnostics(2);
            var cancelled = new FutureTask<Boolean>(() -> {
                try {
                    diagnostics.run(request, DistributedBatch.Scheduling.DYNAMIC, result -> {});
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
                var snapshot = diagnostics.snapshot();
                check(snapshot.dropped() > 0 && snapshot.events().size() == 2
                        && snapshot.events().getLast().type() == BatchDiagnostics.Type.RUN_INTERRUPTED,
                        "Cancellation or bounded diagnostic retention failed");
                var directory = Files.createTempDirectory("cybershield-diagnostics-");
                var csv = directory.resolve("events.csv");
                try {
                    snapshot.exportCsv(csv);
                    check(Files.readAllLines(csv).size() == 3
                            && Files.readString(csv).contains(snapshot.executionId().toString()), "Invalid trace CSV");
                    check(Files.readAllLines(csv).getFirst().endsWith(",schemaVersion")
                            && Files.readAllLines(csv).get(1).endsWith(",1")
                            && snapshot.byExecution(snapshot.executionId()).equals(snapshot.events())
                            && snapshot.byExecution(java.util.UUID.randomUUID()).isEmpty(),
                            "Trace schema or execution filter is incompatible");
                    try {
                        snapshot.exportCsv(csv);
                        throw new AssertionError("Diagnostic export overwrote existing CSV");
                    } catch (java.nio.file.FileAlreadyExistsException expected) {
                        check(Files.readAllLines(csv).size() == 3, "Overwriting altered original CSV");
                    }
                    var invalid = new BatchDiagnostics.Event(snapshot.executionId(), 1, 0, null, 0, 0, 0,
                            null, null, 0);
                    var failed = new BatchDiagnostics.Snapshot(snapshot.executionId(), 0, List.of(invalid));
                    var partial = directory.resolve("partial.csv");
                    try {
                        failed.exportCsv(partial);
                        throw new AssertionError("An invalid trace unexpectedly exported.");
                    } catch (NullPointerException expected) {
                        check(Files.notExists(partial), "Failed trace left a published CSV.");
                    } finally {
                        Files.deleteIfExists(partial);
                    }
                } finally {
                    Files.deleteIfExists(csv);
                    Files.delete(directory);
                }
            } finally {
                thread.interrupt();
            }
        }
    }

    private static void verifyCheckpointRestart() throws Exception {
        var tasks = DistributedBatch.chainWorkload(20, 19, 5);
        var directory = Files.createTempDirectory("cybershield-checkpoint-checks-");
        var start = new CheckpointedBatch.Configuration(directory, 1, false);
        var resume = new CheckpointedBatch.Configuration(directory, 3, true);
        var options = new DistributedBatch.Options(1000, 1500, 0);
        try (Worker first = new Worker(Reply.HEALTHY, 1);
                Worker restarted = new Worker(Reply.HEALTHY, 2, 2)) {
            var request = new DistributedBatch.Request(tasks, List.of(first.endpoint()), options);
            var next = new DistributedBatch.Request(tasks, List.of(restarted.endpoint()),
                    new DistributedBatch.Options(1000, 1500, 0, 2));
            assertCheckpointRejected(request, resume, "existing checkpoint");
            Files.writeString(start.checkpointFile(), "unrelated");
            assertCheckpointRejected(request, start, "tasks.cscp");
            check(Files.readString(start.checkpointFile()).equals("unrelated"), "Overwrote an unrelated file");
            Files.delete(start.checkpointFile());
            try {
                CheckpointedBatch.run(request, start, progress -> {
                    check(progress.taskId() == 1 && !progress.restored(), "Wrong first checkpoint result");
                    Thread.currentThread().interrupt();
                });
                throw new AssertionError("Expected interruption after checkpointing task 1");
            } catch (InterruptedException expected) {
                first.verify();
            }

            byte[] valid = Files.readAllBytes(resume.checkpointFile());
            var reordered = new ArrayList<>(tasks);
            java.util.Collections.swap(reordered, 0, 1);
            assertCheckpointRejected(new DistributedBatch.Request(reordered, next.endpoints(), next.options()),
                    resume, "different workload");
            byte[] corrupt = valid.clone();
            corrupt[corrupt.length - 1] ^= 1;
            Files.write(resume.checkpointFile(), corrupt);
            assertCheckpointRejected(next, resume, "integrity");
            byte[] unknownVersion = valid.clone();
            unknownVersion[7] = 2;
            signCheckpoint(unknownVersion);
            Files.write(resume.checkpointFile(), unknownVersion);
            assertCheckpointRejected(next, resume, "schema");
            Files.write(resume.checkpointFile(), Arrays.copyOf(valid, valid.length - 1));
            assertCheckpointRejected(next, resume, "size");
            Files.write(resume.checkpointFile(), Arrays.copyOf(valid, valid.length + 1));
            assertCheckpointRejected(next, resume, "size");
            byte[] wrongCount = valid.clone();
            ByteBuffer.wrap(wrongCount).putInt(2 * Integer.BYTES, -3);
            signCheckpoint(wrongCount);
            Files.write(resume.checkpointFile(), wrongCount);
            assertCheckpointRejected(next, resume, "task count -3");
            byte[] invalidTotal = valid.clone();
            ByteBuffer.wrap(invalidTotal).putInt(3 * Integer.BYTES + 32 + Integer.BYTES, -2);
            signCheckpoint(invalidTotal);
            Files.write(resume.checkpointFile(), invalidTotal);
            assertCheckpointRejected(next, resume, "Invalid saved result for task 2");
            Files.write(resume.checkpointFile(), valid);

            var callbacks = new ArrayList<Integer>();
            var results = CheckpointedBatch.run(next, resume, progress -> callbacks.add(progress.taskId()));
            restarted.verify();
            check(callbacks.equals(List.of(1, 2, 3, 4, 5)), "Restart lost original IDs");
            for (int index = 0; index < tasks.size(); index++) {
                var result = results.get(index);
                check(result.taskId() == index + 1 && result.restored() == (index == 0)
                        && result.compromisedCount() == tasks.get(index).sequentialTotal(), "Restart changed a result");
            }
            var restored = CheckpointedBatch.run(request, resume, result -> {});
            check(restored.size() == tasks.size() && restored.stream().allMatch(CheckpointedBatch.Progress::restored),
                    "Final checkpoint is missing completed results");
        } finally {
            Files.deleteIfExists(start.checkpointFile());
            Files.deleteIfExists(directory.resolve("tasks.cscp.lock"));
            Files.delete(directory);
        }
    }

    private static void signCheckpoint(byte[] bytes) throws Exception {
        int digestOffset = bytes.length - 32;
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Arrays.copyOf(bytes, digestOffset));
        System.arraycopy(digest, 0, bytes, digestOffset, digest.length);
    }

    private static void verifySparseCheckpoint() throws Exception {
        var tasks = DistributedBatch.chainWorkload(20, 19, 5);
        var directory = Files.createTempDirectory("cybershield-sparse-checkpoint-");
        var start = new CheckpointedBatch.Configuration(directory, 1, false);
        var resume = new CheckpointedBatch.Configuration(directory, 2, true);
        var lowerIdStarted = new CountDownLatch(1);
        try (var blocked = new Worker(Reply.WAIT_FOR_CANCELLATION, lowerIdStarted, 1);
                var fast = new Worker(Reply.HEALTHY, lowerIdStarted, 1);
                var restarted = new Worker(Reply.HEALTHY, 4)) {
            var request = new DistributedBatch.Request(tasks, List.of(blocked.endpoint(), fast.endpoint()),
                    new DistributedBatch.Options(1000, 3000, 0));
            try {
                CheckpointedBatch.run(request, start, progress -> {
                    check(progress.taskId() == 2 && progress.status() == DistributedBatch.Status.COMPLETED,
                            "The higher-ID task should reach the checkpoint first");
                    Thread.currentThread().interrupt();
                });
                throw new AssertionError("Expected interruption after the sparse save");
            } catch (InterruptedException expected) {
                blocked.verify();
                fast.verify();
            }
            var next = new DistributedBatch.Request(tasks, List.of(restarted.endpoint()),
                    new DistributedBatch.Options(1000, 3000, 0, 4));
            var callbacks = new ArrayList<Integer>();
            var ordered = CheckpointedBatch.run(next, resume, progress -> callbacks.add(progress.taskId()));
            restarted.verify();
            check(callbacks.equals(List.of(2, 1, 3, 4, 5)), "Sparse recovery lost identities or replayed task 2");
            for (int index = 0; index < tasks.size(); index++) {
                var outcome = ordered.get(index);
                check(outcome.taskId() == index + 1 && outcome.restored() == (index == 1)
                        && outcome.compromisedCount() == tasks.get(index).sequentialTotal(), "Wrong sparse recovery result");
            }
        } finally {
            Files.deleteIfExists(start.checkpointFile());
            Files.deleteIfExists(directory.resolve("tasks.cscp.lock"));
            Files.delete(directory);
        }
    }

    private static void assertCheckpointRejected(DistributedBatch.Request request,
            CheckpointedBatch.Configuration configuration, String expectedMessage) throws Exception {
        try {
            CheckpointedBatch.run(request, configuration, progress -> {
                throw new AssertionError("Rejected run should have no progress");
            });
            throw new AssertionError("Invalid checkpoint configuration was accepted");
        } catch (java.io.IOException failure) {
            check(failure.getMessage().contains(expectedMessage), "Unexpected checkpoint error: " + failure);
        }
    }

    private static void verifyFramedAmbiguousCheckpoint() throws Exception {
        var tasks = DistributedBatch.chainWorkload(20, 19, 5);
        var directory = Files.createTempDirectory("cybershield-framed-checkpoint-");
        var start = new CheckpointedBatch.Configuration(directory, 1, false);
        var resume = new CheckpointedBatch.Configuration(directory, 2, true);
        var framed = WorkerProtocol.FRAMED_V1;
        try (var first = new Worker(Reply.LOST_SECOND, framed, null, 3);
                var replacement = new Worker(Reply.HEALTHY, framed, null, 4)) {
            var initial = new DistributedBatch.Request(tasks, List.of(first.endpoint()),
                    new DistributedBatch.Options(1000, 3000, 0, 3, framed));
            var firstRun = CheckpointedBatch.runWithReport(initial, start, result -> {});
            var before = firstRun.results();
            check(firstRun.summary().equals(new CheckpointedBatch.Summary(0, 1, 4, 2, 2, 1)),
                    "First framed recovery report has incorrect durable or ambiguous attempt counts");
            first.verify();
            check(before.getFirst().status() == DistributedBatch.Status.COMPLETED
                    && before.get(1).status() == DistributedBatch.Status.TRANSPORT_FAILURE
                    && before.get(1).failureKind() == DistributedBatch.FailureKind.CONNECTION_CLOSED
                    && before.get(2).status() == DistributedBatch.Status.NO_WORKER,
                    "The completed prefix, attempted task and unsent suffix were not distinguished");
            var restart = new DistributedBatch.Request(tasks, List.of(replacement.endpoint()),
                    new DistributedBatch.Options(1000, 3000, 0, 4, framed));
            var callbacks = new ArrayList<Integer>();
            var resumed = CheckpointedBatch.runWithReport(restart, resume, result -> callbacks.add(result.taskId()));
            var after = resumed.results();
            replacement.verify();
            check(resumed.summary().equals(new CheckpointedBatch.Summary(1, 4, 0, 2, 4, 0)),
                    "Resumed report counted work from the prior attempt");
            var reread = CheckpointedBatch.runWithReport(restart, resume, result -> {});
            check(reread.summary().equals(new CheckpointedBatch.Summary(5, 0, 0, 0, 0, 0)),
                    "A fully restored batch claimed work or checkpoint writes");
            check(callbacks.equals(List.of(1, 2, 3, 4, 5)) && after.getFirst().restored()
                    && after.subList(1, 5).stream().noneMatch(CheckpointedBatch.Progress::restored),
                    "The framed checkpoint treated an ambiguous attempt as a durable completion");
            for (int index = 0; index < tasks.size(); index++) {
                check(after.get(index).compromisedCount() == tasks.get(index).sequentialTotal(),
                        "The restarted framed batch changed a verified total");
            }
        } finally {
            Files.deleteIfExists(start.checkpointFile());
            Files.deleteIfExists(directory.resolve("tasks.cscp.lock"));
            Files.delete(directory);
        }
    }

    private static void verifyMalformedFramedReply(Reply reply, DistributedBatch.FailureKind kind) throws Exception {
        var framed = WorkerProtocol.FRAMED_V1;
        try (var worker = new Worker(reply, framed, null, 2)) {
            var request = new DistributedBatch.Request(DistributedBatch.chainWorkload(8, 7, 2), List.of(worker.endpoint()),
                    new DistributedBatch.Options(1000, 2000, 0, 2, framed));
            var report = DistributedBatch.run(request, result -> {});
            worker.verify();
            check(report.attempts().size() == 1 && report.results().getFirst().failureKind() == kind
                    && report.attempts().getFirst().possiblyExecuted() == kind.retryable()
                    && report.results().getLast().status() == DistributedBatch.Status.NO_WORKER,
                    "Malformed frame produced the wrong outcome or attempted a second task: " + reply);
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
        verifyCheckpointRestart();
        verifySparseCheckpoint();
        verifyFramedAmbiguousCheckpoint();
        verifyMalformedFramedReply(Reply.WRONG_RESULT_FRAME_TYPE, DistributedBatch.FailureKind.PROTOCOL);
        verifyMalformedFramedReply(Reply.WRONG_RESULT_FRAME_LENGTH, DistributedBatch.FailureKind.PROTOCOL);
        verifyMalformedFramedReply(Reply.TRUNCATED_RESULT_FRAME, DistributedBatch.FailureKind.CONNECTION_CLOSED);
        System.out.println("PASS: Multi-task prefixes, lost replies, retry limits and invalid response handling");
    }
}
