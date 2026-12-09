package cybershield;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Runs independent chain simulations through explicitly configured workers. */
public final class DistributedBatch {
    public record Task(int computers, int steps, int scenario) {
        public Task {
            if (computers < 3 || computers > 1000 || steps < 0 || steps > 1000
                    || scenario < NetworkFactory.NO_DEFENCE || scenario > NetworkFactory.PROTECTION) {
                throw new IllegalArgumentException("Task must satisfy the worker protocol bounds.");
            }
        }

        /** Runs this workload locally on a fresh chain using the sequential simulator. */
        public int sequentialTotal() {
            Network network = NetworkFactory.createChainScenario(computers, scenario);
            ScenarioTask reference = new ScenarioTask(network, steps);
            reference.run();
            return reference.getCompromisedCount();
        }

        int expectedTotal() {
            return switch (scenario) {
                case NetworkFactory.ISOLATION -> 1;
                case NetworkFactory.PROTECTION -> Math.min(steps + 1, computers / 2);
                default -> Math.min(steps + 1, computers);
            };
        }
    }

    public record Options(int connectTimeoutMs, int readTimeoutMs, int maxReassignments, int connectionBatchSize,
            WorkerProtocol protocol) {
        public Options(int connectTimeoutMs, int readTimeoutMs, int maxReassignments) {
            this(connectTimeoutMs, readTimeoutMs, maxReassignments, 1);
        }

        public Options(int connectTimeoutMs, int readTimeoutMs, int maxReassignments, int connectionBatchSize) {
            this(connectTimeoutMs, readTimeoutMs, maxReassignments, connectionBatchSize, WorkerProtocol.LEGACY);
        }

        public Options {
            Objects.requireNonNull(protocol, "protocol");
            if (connectTimeoutMs < 1 || readTimeoutMs < 1
                    || maxReassignments < 0 || maxReassignments > 5) {
                throw new IllegalArgumentException("Use positive timeouts and 0 to 5 reassignments.");
            }
            if (connectionBatchSize < 1 || connectionBatchSize > WorkerProtocol.MAX_TASKS) {
                throw new IllegalArgumentException("Use 1 to 100 tasks per connection.");
            }
        }
    }

    public record Request(List<Task> tasks, List<InetSocketAddress> endpoints, Options options) {
        public Request {
            tasks = List.copyOf(tasks);
            endpoints = List.copyOf(endpoints);
            Objects.requireNonNull(options, "options");
            if (endpoints.isEmpty() || endpoints.size() > 64
                    || new HashSet<>(endpoints).size() != endpoints.size()
                    || endpoints.stream().anyMatch(endpoint -> endpoint.isUnresolved() || endpoint.getPort() == 0)) {
                throw new IllegalArgumentException(
                        "Supply 1 to 64 distinct resolved worker endpoints with valid ports.");
            }
        }
    }

    public enum Scheduling { DYNAMIC, CONTIGUOUS, ROUND_ROBIN }

    public record WorkerCapacity(InetSocketAddress endpoint, int weight) {
        public WorkerCapacity {
            Objects.requireNonNull(endpoint, "endpoint");
            if (weight < 1) {
                throw new IllegalArgumentException("Worker capacity weight must be positive.");
            }
        }
    }

    public enum Status { COMPLETED, TRANSPORT_FAILURE, INVALID_RESPONSE, NO_WORKER }

    public enum FailureKind {
        CONNECTION_REFUSED(true), CONNECT_TIMEOUT(true), READ_TIMEOUT(true), CONNECTION_CLOSED(true),
        TRANSPORT(true), PROTOCOL(false), RESULT_MISMATCH(false), NO_WORKER(false);

        private final boolean retryable;

        FailureKind(boolean retryable) {
            this.retryable = retryable;
        }

        public boolean retryable() {
            return retryable;
        }
    }

    public enum Availability { UNOBSERVED, AVAILABLE, UNAVAILABLE }

    public record Result(int taskId, InetSocketAddress endpoint, int attempts, Status status,
            Integer compromisedCount, String error, FailureKind failureKind) {
        public Result(int taskId, InetSocketAddress endpoint, int attempts, Status status,
                Integer compromisedCount, String error) {
            this(taskId, endpoint, attempts, status, compromisedCount, error, null);
        }
    }

    public record WorkerStats(InetSocketAddress endpoint, int attempts, int completed,
            long requestNanos, Status lastStatus, Instant lastSuccessfulRequest) {
        public WorkerStats(InetSocketAddress endpoint, int attempts, int completed, long requestNanos,
                Status lastStatus) {
            this(endpoint, attempts, completed, requestNanos, lastStatus, null);
        }

        /** Availability observed by the scheduler within this batch. */
        public Availability availability() {
            if (lastStatus == null) {
                return Availability.UNOBSERVED;
            }
            return lastStatus == Status.COMPLETED ? Availability.AVAILABLE : Availability.UNAVAILABLE;
        }

        /** Completed tasks per second of cumulative measured request time. */
        public double completionsPerRequestSecond() {
            return requestNanos == 0 ? 0 : completed * 1_000_000_000.0 / requestNanos;
        }
    }

    public record ExchangeTiming(long connectNanos, long requestWriteNanos, long responseReadNanos) {
    }

    public record Attempt(Result outcome, long elapsedNanos, ExchangeTiming timing, boolean possiblyExecuted) {
        public Attempt(Result outcome, long elapsedNanos, ExchangeTiming timing) {
            this(outcome, elapsedNanos, timing, false);
        }

        public Attempt(Result outcome, long elapsedNanos) {
            this(outcome, elapsedNanos, null);
        }
    }

    public record Connection(InetSocketAddress endpoint, boolean connected, int selectedTasks,
            int attemptedTasks, int completedTasks, long elapsedNanos) {
    }

    public record Report(List<Result> results, List<WorkerStats> workers, long elapsedNanos, List<Attempt> attempts,
            List<Connection> connections) {
        public Report(List<Result> results, List<WorkerStats> workers, long elapsedNanos, List<Attempt> attempts) {
            this(results, workers, elapsedNanos, attempts, List.of());
        }

        public Report(List<Result> results, List<WorkerStats> workers, long elapsedNanos) {
            this(results, workers, elapsedNanos, List.of());
        }

        public Report {
            results = List.copyOf(results);
            workers = List.copyOf(workers);
            attempts = List.copyOf(attempts);
            connections = List.copyOf(connections);
        }

        public long establishedConnections() {
            return connections.stream().filter(Connection::connected).count();
        }

        /** Difference between the highest and lowest completed-task counts for configured workers. */
        public int completedTaskSpread() {
            var counts = workers.stream().mapToInt(WorkerStats::completed).summaryStatistics();
            return counts.getCount() == 0 ? 0 : counts.getMax() - counts.getMin();
        }

        public long recoveredTasks() {
            return results.stream().filter(result -> result.status() == Status.COMPLETED && result.attempts() > 1).count();
        }

        public long retryAttempts() {
            return attempts.stream().filter(attempt -> attempt.outcome().attempts() > 1).count();
        }
    }

    private record Active(List<Integer> tasks, int workerIndex, Socket socket) {
    }

    private record Outcome(Status status, Integer count, String error, FailureKind failureKind,
            long nanos, ExchangeTiming timing, boolean possiblyExecuted) {
    }

    private record SessionOutcome(List<Outcome> outcomes, Connection connection) {
    }

    private DistributedBatch() {
    }

    /** Builds a repeatable chain workload in no-defence, isolation and protection order. */
    public static List<Task> chainWorkload(int computers, int steps, int taskCount) {
        if (taskCount < 1 || taskCount > 100) {
            throw new IllegalArgumentException("Use 1 to 100 workload tasks.");
        }
        List<Task> tasks = new ArrayList<>(taskCount);
        int[] scenarios = {NetworkFactory.NO_DEFENCE, NetworkFactory.ISOLATION, NetworkFactory.PROTECTION};
        for (int index = 0; index < taskCount; index++) {
            tasks.add(new Task(computers, steps, scenarios[index % scenarios.length]));
        }
        return List.copyOf(tasks);
    }

    public static Report run(List<Task> tasks, List<InetSocketAddress> endpoints, Options options,
            Consumer<Result> onResult) throws InterruptedException {
        return run(new Request(tasks, endpoints, options), onResult);
    }

    /** Delivers one progress result per finished task on the caller's thread. */
    public static Report run(Request batch, Consumer<Result> onResult) throws InterruptedException {
        return run(batch, Scheduling.DYNAMIC, onResult);
    }

    /** Runs the batch with the requested initial assignment policy. */
    public static Report run(Request batch, Scheduling scheduling, Consumer<Result> onResult)
            throws InterruptedException {
        return run(batch, scheduling, null, onResult, null);
    }

    /** Reuses the same durable slots across retries of one ordered workload. */
    public static Report runDurable(Request batch, Scheduling scheduling, UUID executionId, Consumer<Result> onResult)
            throws InterruptedException {
        if (batch.options().protocol() != WorkerProtocol.FRAMED_DURABLE_V1) {
            throw new IllegalArgumentException("Durable runs require FRAMED_DURABLE_V1.");
        }
        return run(batch, scheduling, null, onResult, null, Objects.requireNonNull(executionId, "executionId"));
    }

    static Report runObserved(Request batch, Scheduling scheduling, Consumer<Result> onResult,
            BatchDiagnostics diagnostics) throws InterruptedException {
        return run(batch, scheduling, null, onResult, diagnostics);
    }

    /** Assigns contiguous blocks in proportion to the workers' configured weights. */
    public static Report runWeighted(List<Task> tasks, List<WorkerCapacity> workers, Options options,
            Consumer<Result> onResult) throws InterruptedException {
        List<WorkerCapacity> capacities = List.copyOf(workers);
        Request batch = new Request(tasks, capacities.stream().map(WorkerCapacity::endpoint).toList(), options);
        int[] counts = weightedTaskCounts(batch.tasks().size(), capacities);
        return run(batch, Scheduling.CONTIGUOUS, counts, onResult, null);
    }

    private static int[] weightedTaskCounts(int taskCount, List<WorkerCapacity> capacities) {
        long totalWeight = capacities.stream().mapToLong(WorkerCapacity::weight).sum();
        int[] counts = new int[capacities.size()];
        long[] remainders = new long[capacities.size()];
        List<Integer> order = new ArrayList<>(capacities.size());
        int unassigned = taskCount;
        for (int worker = 0; worker < capacities.size(); worker++) {
            long weightedTasks = (long) taskCount * capacities.get(worker).weight();
            counts[worker] = (int) (weightedTasks / totalWeight);
            remainders[worker] = weightedTasks % totalWeight;
            order.add(worker);
            unassigned -= counts[worker];
        }
        order.sort(Comparator.comparingLong((Integer worker) -> remainders[worker]).reversed());
        for (int index = 0; index < unassigned; index++) {
            counts[order.get(index)]++;
        }
        return counts;
    }

    private static Report run(Request batch, Scheduling scheduling, int[] weightedCounts,
            Consumer<Result> onResult, BatchDiagnostics diagnostics) throws InterruptedException {
        UUID executionId = batch.options().protocol() == WorkerProtocol.FRAMED_DURABLE_V1 ? UUID.randomUUID() : null;
        return run(batch, scheduling, weightedCounts, onResult, diagnostics, executionId);
    }

    private static Report run(Request batch, Scheduling scheduling, int[] weightedCounts,
            Consumer<Result> onResult, BatchDiagnostics diagnostics, UUID executionId) throws InterruptedException {
        List<Task> workload = batch.tasks();
        List<InetSocketAddress> workers = batch.endpoints();
        Options options = batch.options();
        Objects.requireNonNull(scheduling, "scheduling");
        Objects.requireNonNull(onResult, "onResult");

        ArrayDeque<Integer> shared = new ArrayDeque<>();
        List<ArrayDeque<Integer>> assignments = new ArrayList<>(workers.size());
        ArrayDeque<Integer> available = new ArrayDeque<>();
        WorkerStats[] stats = new WorkerStats[workers.size()];
        for (int worker = 0; worker < workers.size(); worker++) {
            available.addLast(worker);
            assignments.add(new ArrayDeque<>());
            stats[worker] = new WorkerStats(workers.get(worker), 0, 0, 0, null);
        }
        if (scheduling == Scheduling.DYNAMIC) {
            for (int task = 0; task < workload.size(); task++) {
                shared.addLast(task);
            }
        } else if (scheduling == Scheduling.ROUND_ROBIN) {
            for (int task = 0; task < workload.size(); task++) {
                assignments.get(task % workers.size()).addLast(task);
            }
        } else {
            int task = 0;
            for (int worker = 0; worker < workers.size(); worker++) {
                int count = weightedCounts == null
                        ? workload.size() / workers.size() + (worker < workload.size() % workers.size() ? 1 : 0)
                        : weightedCounts[worker];
                for (int index = 0; index < count; index++) {
                    assignments.get(worker).addLast(task++);
                }
            }
        }
        Result[] results = new Result[workload.size()];
        Result[] lastFailures = new Result[workload.size()];
        int[] attempts = new int[workload.size()];
        List<Attempt> history = new ArrayList<>();
        List<Connection> connections = new ArrayList<>();
        Map<Future<SessionOutcome>, Active> active = new HashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(workers.size());
        ExecutorCompletionService<SessionOutcome> completions = new ExecutorCompletionService<>(pool);
        long start = System.nanoTime();

        try {
            while (true) {
                int idleWorkers = available.size();
                for (int index = 0; index < idleWorkers; index++) {
                    int worker = available.removeFirst();
                    ArrayDeque<Integer> assigned = assignments.get(worker);
                    int remainingWorkers = idleWorkers - index;
                    int sharedLimit = shared.isEmpty() ? 0 : 1 + (shared.size() - 1) / remainingWorkers;
                    List<Integer> selected = new ArrayList<>();
                    while (selected.size() < options.connectionBatchSize() && selected.size() < sharedLimit) {
                        selected.add(shared.removeFirst());
                    }
                    while (selected.size() < options.connectionBatchSize() && !assigned.isEmpty()) {
                        selected.add(assigned.removeFirst());
                    }
                    if (selected.isEmpty()) {
                        available.addLast(worker);
                        continue;
                    }
                    Socket socket = new Socket();
                    Active request = new Active(selected, worker, socket);
                    BiConsumer<Integer, WorkerExchange.WriteStage> requestObserver;
                    if (diagnostics != null) {
                        var plannedAttempts = selected.stream().map(task -> attempts[task] + 1).toList();
                        requestObserver = (id, stage) -> diagnostics.record(
                                stage == WorkerExchange.WriteStage.STARTED ? BatchDiagnostics.Type.TASK_WRITE_STARTED
                                        : BatchDiagnostics.Type.TASK_DISPATCHED,
                                worker + 1, selected.get(id - 1) + 1, plannedAttempts.get(id - 1), null, null, 0);
                        diagnostics.record(BatchDiagnostics.Type.SESSION_SELECTED, worker + 1, selected.getFirst() + 1,
                                0, null, null, 0);
                        for (int task : selected) {
                            diagnostics.record(BatchDiagnostics.Type.TASK_SELECTED,
                                    worker + 1, task + 1, attempts[task] + 1, null, null, 0);
                            if (lastFailures[task] != null && !workers.get(worker).equals(lastFailures[task].endpoint())) {
                                diagnostics.record(BatchDiagnostics.Type.TASK_REASSIGNED,
                                        worker + 1, task + 1, attempts[task] + 1, null, null, 0);
                            }
                        }
                    } else {
                        requestObserver = null;
                    }
                    Future<SessionOutcome> future = completions.submit(() -> exchange(socket,
                            workers.get(worker), workload, request.tasks(), options, requestObserver, executionId));
                    active.put(future, request);
                }
                if (active.isEmpty()) {
                    break;
                }

                Future<SessionOutcome> finished = completions.take();
                Active request = active.remove(finished);
                SessionOutcome session = finished.get();
                connections.add(session.connection());
                List<Outcome> outcomes = session.outcomes();
                int worker = request.workerIndex();
                if (diagnostics != null) {
                    var terminal = outcomes.getLast();
                    diagnostics.record(BatchDiagnostics.Type.SESSION_FINISHED, worker + 1,
                            request.tasks().getFirst() + 1, 0, terminal.status(), terminal.failureKind(),
                            session.connection().elapsedNanos());
                }
                for (int index = 0; index < outcomes.size(); index++) {
                    Outcome outcome = outcomes.get(index);
                    int task = request.tasks().get(index);
                    attempts[task]++;
                    WorkerStats previous = stats[worker];
                    boolean completed = outcome.status() == Status.COMPLETED;
                    stats[worker] = new WorkerStats(previous.endpoint(), previous.attempts() + 1,
                            previous.completed() + (completed ? 1 : 0),
                            previous.requestNanos() + outcome.nanos(), outcome.status(),
                            completed ? Instant.now() : previous.lastSuccessfulRequest());
                    Result result = new Result(task + 1, previous.endpoint(), attempts[task],
                            outcome.status(), outcome.count(), outcome.error(), outcome.failureKind());
                    history.add(new Attempt(result, outcome.nanos(), outcome.timing(), outcome.possiblyExecuted()));
                    if (diagnostics != null && outcome.possiblyExecuted()) {
                        diagnostics.record(BatchDiagnostics.Type.TASK_ATTEMPT_UNCERTAIN, worker + 1, result.taskId(),
                                attempts[task], result.status(), result.failureKind(), outcome.nanos());
                    }
                    if (outcome.status() == Status.TRANSPORT_FAILURE
                            && attempts[task] <= options.maxReassignments()) {
                        lastFailures[task] = result;
                        shared.addFirst(task);
                        if (diagnostics != null) {
                            diagnostics.record(BatchDiagnostics.Type.RETRY_QUEUED, worker + 1, result.taskId(),
                                    result.attempts(), result.status(), result.failureKind(), outcome.nanos());
                        }
                    } else {
                        results[task] = result;
                        if (diagnostics != null) {
                            diagnostics.taskFinished(result, worker + 1, outcome.nanos());
                        }
                        onResult.accept(result);
                    }
                }

                if (outcomes.getLast().status() == Status.COMPLETED) {
                    available.addLast(worker);
                } else {
                    // Recover tasks whose requests were never started without charging retries.
                    var unsent = request.tasks().subList(outcomes.size(), request.tasks().size());
                    if (diagnostics != null) {
                        for (int task : unsent) {
                            diagnostics.record(BatchDiagnostics.Type.TASK_UNSENT_RETURNED, worker + 1, task + 1,
                                    attempts[task] + 1, null, null, 0);
                        }
                    }
                    shared.addAll(unsent);
                    ArrayDeque<Integer> abandoned = assignments.get(worker);
                    shared.addAll(abandoned);
                    abandoned.clear();
                }
            }

            for (int task = 0; task < results.length; task++) {
                if (results[task] != null) {
                    continue;
                }
                Result result = lastFailures[task];
                if (result == null) {
                    result = new Result(task + 1, null, 0, Status.NO_WORKER, null,
                            "No worker remains available.", FailureKind.NO_WORKER);
                }
                results[task] = result;
                if (diagnostics != null) {
                    diagnostics.taskFinished(result, result.endpoint() == null ? 0 : workers.indexOf(result.endpoint()) + 1,
                            0);
                }
                onResult.accept(result);
            }
            return new Report(Arrays.asList(results), Arrays.asList(stats), System.nanoTime() - start, history, connections);
        } catch (ExecutionException failure) {
            throw new IllegalStateException("Unexpected worker request failure.", failure.getCause());
        } finally {
            for (Active request : active.values()) {
                try {
                    request.socket().close();
                } catch (IOException ignored) {
                    // Continue closing the other pending connections.
                }
            }
            pool.shutdownNow();
        }
    }

    private static SessionOutcome exchange(Socket socket, InetSocketAddress endpoint, List<Task> workload,
            List<Integer> selected, Options options, BiConsumer<Integer, WorkerExchange.WriteStage> requestObserver,
            UUID executionId) {
        List<Outcome> outcomes = new ArrayList<>(selected.size());
        long sessionStarted = System.nanoTime();
        long started = sessionStarted;
        int completed = 0;
        try {
            WorkerExchange.Session session = WorkerExchange.open(socket, endpoint, selected.size(),
                    options.connectTimeoutMs(), options.readTimeoutMs(), options.protocol());
            for (int index = 0; index < selected.size(); index++) {
                int slot = selected.get(index) + 1;
                Task task = workload.get(slot - 1);
                try {
                    var identity = executionId == null ? null : DurableTaskIdentity.forTask(executionId, slot, task);
                    WorkerExchange.TimedResponse response = session.execute(index + 1, task, requestObserver, identity);
                    int count = response.count();
                    if (count != task.expectedTotal()) {
                        outcomes.add(new Outcome(Status.INVALID_RESPONSE, null,
                                "Expected " + task.expectedTotal() + " compromised computers, received " + count,
                                FailureKind.RESULT_MISMATCH, System.nanoTime() - started, response.timing(), false));
                        break;
                    }
                    outcomes.add(new Outcome(Status.COMPLETED, count, null, null,
                            System.nanoTime() - started, response.timing(), false));
                    completed++;
                } catch (IOException failure) {
                    outcomes.add(failed(failure, started, true));
                    break;
                }
                started = System.nanoTime();
            }
        } catch (IOException failure) {
            outcomes.add(failed(failure, started, false));
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
                // Valid replies remain usable after the connection closes.
            }
        }
        return new SessionOutcome(outcomes, new Connection(endpoint, socket.isConnected(),
                selected.size(), outcomes.size(), completed, System.nanoTime() - sessionStarted));
    }

    private static Outcome failed(IOException failure, long started, boolean startedTask) {
        FailureKind kind = WorkerExchange.classify(failure);
        Status status = kind.retryable() ? Status.TRANSPORT_FAILURE : Status.INVALID_RESPONSE;
        return new Outcome(status, null, failure.toString(), kind, System.nanoTime() - started, null,
                startedTask && kind.retryable());
    }
}
