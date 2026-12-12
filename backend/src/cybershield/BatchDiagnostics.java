package cybershield;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

/** Bounded scheduler events for one independent distributed execution. */
public final class BatchDiagnostics {
    public enum Type {
        RUN_STARTED, SESSION_SELECTED, TASK_SELECTED, TASK_WRITE_STARTED, TASK_DISPATCHED, TASK_REASSIGNED, SESSION_FINISHED,
        TASK_UNSENT_RETURNED, TASK_ATTEMPT_UNCERTAIN, RETRY_QUEUED, TASK_FINISHED,
        RUN_FINISHED, RUN_INTERRUPTED, RUN_FAILED
    }

    public record Event(UUID executionId, long sequence, long elapsedNanos, Type type, int worker,
            int taskId, int attempt, DistributedBatch.Status status, DistributedBatch.FailureKind failure,
            long operationNanos) {
    }

    public record Snapshot(UUID executionId, long dropped, List<Event> events) {
        public Snapshot {
            events = List.copyOf(events);
        }

        public List<Event> byWorker(int worker) {
            return events.stream().filter(event -> event.worker() == worker).toList();
        }

        public List<Event> byExecution(UUID requestedExecution) {
            return executionId.equals(requestedExecution) ? events : List.of();
        }

        public Path exportCsv(Path destination) throws IOException {
            Path target = destination.toAbsolutePath().normalize();
            if (target.getFileName() == null) {
                throw new IllegalArgumentException("The diagnostics destination must name a file.");
            }
            Path temporary = Files.createTempFile(target.getParent(), ".cybershield-trace-", ".csv");
            try {
                try (var writer = Files.newBufferedWriter(temporary)) {
                    writeCsv(writer);
                }
                Files.move(temporary, target);
                return destination;
            } finally {
                Files.deleteIfExists(temporary);
            }
        }

        private void writeCsv(BufferedWriter writer) throws IOException {
            writer.write("executionId,sequence,elapsedNanos,type,worker,taskId,attempt,status,failure,"
                    + "operationNanos,droppedBeforeSnapshot,schemaVersion");
            writer.newLine();
            for (var event : events) {
                writer.write(String.join(",", event.executionId().toString(), Long.toString(event.sequence()),
                        Long.toString(event.elapsedNanos()), event.type().name(), Integer.toString(event.worker()),
                        Integer.toString(event.taskId()), Integer.toString(event.attempt()),
                        event.status() == null ? "" : event.status().name(),
                        event.failure() == null ? "" : event.failure().name(),
                        Long.toString(event.operationNanos()), Long.toString(dropped), "1"));
                writer.newLine();
            }
        }
    }

    private final UUID executionId = UUID.randomUUID();
    private final int capacity;
    private final ArrayDeque<Event> recent = new ArrayDeque<>();
    private long started;
    private long sequence;
    private long dropped;

    public BatchDiagnostics(int capacity) {
        if (capacity < 1 || capacity > 100_000) {
            throw new IllegalArgumentException("Retain between 1 and 100000 diagnostic events.");
        }
        this.capacity = capacity;
    }

    public DistributedBatch.Report run(DistributedBatch.Request request, DistributedBatch.Scheduling scheduling,
            Consumer<DistributedBatch.Result> onResult) throws InterruptedException {
        begin();
        try {
            var report = DistributedBatch.runObserved(request, scheduling, onResult, this);
            record(Type.RUN_FINISHED, 0, 0, 0, null, null, report.elapsedNanos());
            return report;
        } catch (InterruptedException failure) {
            record(Type.RUN_INTERRUPTED, 0, 0, 0, null, null, 0);
            throw failure;
        } catch (RuntimeException | Error failure) {
            record(Type.RUN_FAILED, 0, 0, 0, null, null, 0);
            throw failure;
        }
    }

    private synchronized void begin() {
        if (sequence != 0) {
            throw new IllegalStateException("Use one diagnostic recorder per execution.");
        }
        started = System.nanoTime();
        record(Type.RUN_STARTED, 0, 0, 0, null, null, 0);
    }

    public synchronized Snapshot snapshot() {
        return new Snapshot(executionId, dropped, List.copyOf(recent));
    }

    synchronized void record(Type type, int worker, int taskId, int attempt, DistributedBatch.Status status,
            DistributedBatch.FailureKind failure, long operationNanos) {
        if (recent.size() == capacity) {
            recent.removeFirst();
            dropped++;
        }
        recent.addLast(new Event(executionId, ++sequence, System.nanoTime() - started, type,
                worker, taskId, attempt, status, failure, operationNanos));
    }

    void taskFinished(DistributedBatch.Result result, int worker, long operationNanos) {
        record(Type.TASK_FINISHED, worker, result.taskId(), result.attempts(), result.status(), result.failureKind(),
                operationNanos);
    }
}
