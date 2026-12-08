package cybershield;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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

    public record Options(int connectTimeoutMs, int readTimeoutMs, int maxReassignments) {
        public Options {
            if (connectTimeoutMs < 1 || readTimeoutMs < 1
                    || maxReassignments < 0 || maxReassignments > 5) {
                throw new IllegalArgumentException("Use positive timeouts and 0 to 5 reassignments.");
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

    public enum Status { COMPLETED, TRANSPORT_FAILURE, INVALID_RESPONSE, NO_WORKER }

    public record Result(int taskId, InetSocketAddress endpoint, int attempts, Status status,
            Integer compromisedCount, String error) {
    }

    public record WorkerStats(InetSocketAddress endpoint, int attempts, int completed,
            long requestNanos, Status lastStatus) {
    }

    public record Report(List<Result> results, List<WorkerStats> workers, long elapsedNanos) {
        public Report {
            results = List.copyOf(results);
            workers = List.copyOf(workers);
        }
    }

    private record Active(int taskIndex, int workerIndex, Socket socket) {
    }

    private record Outcome(Status status, Integer count, String error, long nanos) {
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
        List<Task> workload = batch.tasks();
        List<InetSocketAddress> workers = batch.endpoints();
        Options options = batch.options();
        Objects.requireNonNull(onResult, "onResult");

        ArrayDeque<Integer> pending = new ArrayDeque<>();
        for (int task = 0; task < workload.size(); task++) {
            pending.addLast(task);
        }
        ArrayDeque<Integer> available = new ArrayDeque<>();
        WorkerStats[] stats = new WorkerStats[workers.size()];
        for (int worker = 0; worker < workers.size(); worker++) {
            available.addLast(worker);
            stats[worker] = new WorkerStats(workers.get(worker), 0, 0, 0, null);
        }
        Result[] results = new Result[workload.size()];
        Result[] lastFailures = new Result[workload.size()];
        int[] attempts = new int[workload.size()];
        Map<Future<Outcome>, Active> active = new HashMap<>();
        ExecutorService pool = Executors.newFixedThreadPool(workers.size());
        ExecutorCompletionService<Outcome> completions = new ExecutorCompletionService<>(pool);
        long start = System.nanoTime();

        try {
            while (!pending.isEmpty() || !active.isEmpty()) {
                while (!pending.isEmpty() && !available.isEmpty()) {
                    int task = pending.removeFirst();
                    int worker = available.removeFirst();
                    Socket socket = new Socket();
                    Active request = new Active(task, worker, socket);
                    Future<Outcome> future = completions.submit(() -> exchange(socket,
                            workers.get(worker), workload.get(task), options));
                    active.put(future, request);
                    attempts[task]++;
                }
                if (active.isEmpty()) {
                    break;
                }

                Future<Outcome> finished = completions.take();
                Active request = active.remove(finished);
                Outcome outcome = finished.get();
                int task = request.taskIndex();
                int worker = request.workerIndex();
                WorkerStats previous = stats[worker];
                boolean completed = outcome.status() == Status.COMPLETED;
                stats[worker] = new WorkerStats(previous.endpoint(), previous.attempts() + 1,
                        previous.completed() + (completed ? 1 : 0),
                        previous.requestNanos() + outcome.nanos(), outcome.status());
                Result result = new Result(task + 1, previous.endpoint(), attempts[task],
                        outcome.status(), outcome.count(), outcome.error());

                if (completed) {
                    available.addLast(worker);
                }
                if (outcome.status() == Status.TRANSPORT_FAILURE
                        && attempts[task] <= options.maxReassignments()) {
                    lastFailures[task] = result;
                    pending.addFirst(task);
                } else {
                    results[task] = result;
                    onResult.accept(result);
                }
            }

            for (int task : pending) {
                Result result = lastFailures[task];
                if (result == null) {
                    result = new Result(task + 1, null, 0, Status.NO_WORKER, null,
                            "No worker remains available.");
                }
                results[task] = result;
                onResult.accept(result);
            }
            return new Report(Arrays.asList(results), Arrays.asList(stats), System.nanoTime() - start);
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

    private static Outcome exchange(Socket socket, InetSocketAddress endpoint, Task task, Options options) {
        long started = System.nanoTime();
        try (socket) {
            int count = WorkerExchange.execute(socket, endpoint, task.computers(), task.steps(),
                    task.scenario(), options.connectTimeoutMs(), options.readTimeoutMs());
            if (count != task.expectedTotal()) {
                return new Outcome(Status.INVALID_RESPONSE, null,
                        "Expected " + task.expectedTotal() + " compromised computers, received " + count,
                        System.nanoTime() - started);
            }
            return new Outcome(Status.COMPLETED, count, null, System.nanoTime() - started);
        } catch (IOException failure) {
            Status status = WorkerExchange.isTransportFailure(failure)
                    ? Status.TRANSPORT_FAILURE : Status.INVALID_RESPONSE;
            return new Outcome(status, null, failure.toString(), System.nanoTime() - started);
        }
    }
}
