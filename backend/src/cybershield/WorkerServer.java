package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.stream.Collectors;
import java.util.concurrent.atomic.AtomicBoolean;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class WorkerServer {

    private static final String DEFAULT_BIND_ADDRESS =
            "127.0.0.1";

    private static final int DEFAULT_PORT = 5000;

    private static final int DEFAULT_READ_TIMEOUT_MS =
            10000;

    private static final int DEFAULT_MAX_SESSIONS = 1;
    private static final int DEFAULT_CONNECTION_BACKLOG = 16;
    private static final int MAX_CONNECTION_BACKLOG = 64;

    private enum SessionOutcome { ACCEPTED, COMPLETED, DENIED, EXPIRED, IDLE_TIMEOUT, INVALID, TRANSPORT_FAILURE }

    private static final class SessionAccounting {
        private final EnumMap<SessionOutcome, Integer> totals = new EnumMap<>(SessionOutcome.class);

        void record(int session, SessionOutcome outcome, int verifiedTasks) {
            totals.merge(outcome, 1, Integer::sum);
            System.out.println("CS_WORKER_SESSION_V1 " + session + " " + outcome + " " + verifiedTasks);
        }

        int count(SessionOutcome outcome) {
            return totals.getOrDefault(outcome, 0);
        }

        String summary() {
            var fields = new StringJoiner(" ", "CS_WORKER_SESSIONS_V1 ", "");
            for (var outcome : SessionOutcome.values()) {
                fields.add(outcome.name().toLowerCase(Locale.ROOT) + "=" + count(outcome));
            }
            return fields.toString();
        }
    }

    private static void printUsage() {

        System.out.println(
                "Usage: java -cp out cybershield.WorkerServer"
                + " [bind-address] [port]"
                + " [read-timeout-ms] [max-sessions] [health-port]");

        System.out.println(
                "Defaults: 127.0.0.1 5000 10000 1");

        System.out.println(
                "Read timeout must be a positive integer"
                + " in milliseconds.");

        System.out.println(
                "Maximum sessions must be a positive integer.");
        System.out.println("Omit the health port to disable health checks.");
        System.out.println("Set -Dcybershield.sessionTimeoutMs=N for an absolute session limit; 0 disables it.");
        System.out.println("Set -Dcybershield.connectionBacklog=N to request a backlog of 1 to 64 connections.");
    }

    private static void configurationError(String message) {

        System.err.println(
                "Configuration error: " + message);

        printUsage();

        System.exit(2);
    }

    private static int parsePositiveInteger(
            String value,
            String parameter) {

        final int result;

        try {

            result = Integer.parseInt(value);

        } catch (NumberFormatException exception) {

            throw new IllegalArgumentException(
                    parameter
                    + " must be a positive integer.");
        }

        if (result <= 0) {

            throw new IllegalArgumentException(
                    parameter
                    + " must be greater than zero.");
        }

        return result;
    }

    private static int readIntegerProperty(String name, int defaultValue) {
        String value = System.getProperty(name, Integer.toString(defaultValue));
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("Java property " + name + " must be a whole number.", failure);
        }
    }

    private static int processSession(
            Socket connection,
            int readTimeoutMs, WorkerSessionDeadline deadline, DurableTaskResults durableResults) throws IOException {

        connection.setSoTimeout(readTimeoutMs);

        System.out.println(
                "Coordinator connected: "
                + connection.getRemoteSocketAddress());

        try (
                DataInputStream input =
                        new DataInputStream(
                                connection.getInputStream());

                DataOutputStream output =
                        new DataOutputStream(
                                connection.getOutputStream())
        ) {

            deadline.check();
            var greeting = WorkerProtocol.accept(input, output, durableResults != null);
            int taskCount = greeting.tasks();

            System.out.println(
                    "Tasks expected: " + taskCount);

            boolean reportTiming = Boolean.getBoolean("cybershield.workerTiming");
            for (int index = 0;
                    index < taskCount;
                    index++) {

                deadline.check();
                var durable = greeting.protocol() == WorkerProtocol.FRAMED_DURABLE_V1
                        ? WorkerProtocol.readDurableTask(input, index + 1) : null;
                WorkerTaskMessage message = durable == null
                        ? greeting.protocol().readTask(input, index + 1) : durable.message();
                int taskId = message.id();
                DistributedBatch.Task task = message.task();
                System.out.println(
                        "Received task " + taskId
                        + ": computers=" + task.computers()
                        + ", steps=" + task.steps()
                        + ", scenario=" + task.scenario());

                long started = reportTiming ? System.nanoTime() : 0;
                int result;
                if (durable == null) {
                    result = simulate(task, deadline);
                } else {
                    try {
                        var resolution = durableResults.resolve(durable.identity(), task, () -> simulate(task, deadline));
                        result = resolution.compromised();
                        System.out.println("CS_DURABLE_TASK_V1 reused=" + resolution.reused());
                    } catch (DurableTaskResults.SlotConflict conflict) {
                        throw new WorkerProtocol.Violation(WorkerProtocol.Problem.INVALID_TASK, conflict.getMessage(), conflict);
                    }
                }
                long simulationNanos = reportTiming ? System.nanoTime() - started : 0;

                deadline.check();
                greeting.protocol().writeResult(output, new WorkerResponse(taskId, result));
                output.flush();

                System.out.println(
                        "Sent task " + taskId
                        + " result: " + result
                        + " compromised.");
                if (reportTiming) {
                    System.out.println("Task " + taskId + " simulation duration: " + simulationNanos + " ns");
                }
            }

            System.out.println(
                    "All declared tasks processed.");

            return taskCount;
        }
    }

    private static int simulate(DistributedBatch.Task task, WorkerSessionDeadline deadline) throws IOException {
        if (!deadline.enabled()) {
            return task.sequentialTotal();
        }
        var simulator = new SequentialSimulator(NetworkFactory.createChainScenario(task.computers(), task.scenario()));
        for (int step = 0; step < task.steps(); step++) {
            deadline.check();
            simulator.runStep();
        }
        return simulator.getCompromisedCount();
    }

    public record Configuration(InetSocketAddress endpoint, int readTimeoutMs, int maxSessions, int healthPort,
            int sessionTimeoutMs, int connectionBacklog) {
        public Configuration(InetSocketAddress endpoint, int readTimeoutMs, int maxSessions) {
            this(endpoint, readTimeoutMs, maxSessions, 0);
        }

        public Configuration(InetSocketAddress endpoint, int readTimeoutMs, int maxSessions, int healthPort) {
            this(endpoint, readTimeoutMs, maxSessions, healthPort, 0);
        }

        public Configuration(InetSocketAddress endpoint, int readTimeoutMs, int maxSessions, int healthPort,
                int sessionTimeoutMs) {
            this(endpoint, readTimeoutMs, maxSessions, healthPort, sessionTimeoutMs, DEFAULT_CONNECTION_BACKLOG);
        }

        public Configuration {
            if (endpoint.isUnresolved()) {
                throw new IllegalArgumentException("Cannot resolve bind address: " + endpoint.getHostString());
            }
            if (endpoint.getPort() == 0) {
                throw new IllegalArgumentException("Port must be between 1 and 65535.");
            }
            if (readTimeoutMs <= 0 || maxSessions <= 0) {
                throw new IllegalArgumentException("Read timeout and maximum sessions must be positive.");
            }
            if (sessionTimeoutMs < 0) {
                throw new IllegalArgumentException("Absolute session timeout must be zero or a positive integer.");
            }
            if (connectionBacklog < 1 || connectionBacklog > MAX_CONNECTION_BACKLOG) {
                throw new IllegalArgumentException("The connection backlog must be between 1 and 64.");
            }
            if (healthPort < 0 || healthPort > 65535 || healthPort == endpoint.getPort()) {
                throw new IllegalArgumentException("The health port must be between 1 and 65535 and differ from the simulation port.");
            }
        }

        static Configuration fromArguments(String[] args) {
            if (args.length > 5) {
                throw new IllegalArgumentException("Too many arguments.");
            }
            String bindAddress = args.length >= 1 ? args[0].trim() : DEFAULT_BIND_ADDRESS;
            if (bindAddress.isEmpty()) {
                throw new IllegalArgumentException("Bind address cannot be empty.");
            }
            int port = args.length >= 2 ? parsePositiveInteger(args[1], "Port") : DEFAULT_PORT;
            if (port > 65535) {
                throw new IllegalArgumentException("Port must be between 1 and 65535.");
            }
            int readTimeoutMs = args.length >= 3
                    ? parsePositiveInteger(args[2], "Read timeout") : DEFAULT_READ_TIMEOUT_MS;
            int maxSessions = args.length >= 4
                    ? parsePositiveInteger(args[3], "Maximum sessions") : DEFAULT_MAX_SESSIONS;
            int healthPort = args.length == 5 ? parsePositiveInteger(args[4], "Health port") : 0;
            int sessionTimeoutMs = readIntegerProperty("cybershield.sessionTimeoutMs", 0);
            int backlog = readIntegerProperty("cybershield.connectionBacklog", DEFAULT_CONNECTION_BACKLOG);
            return new Configuration(new InetSocketAddress(bindAddress, port), readTimeoutMs, maxSessions, healthPort,
                    sessionTimeoutMs, backlog);
        }
    }

    static Set<InetAddress> allowedPeers(String property) {
        if (property == null) {
            return Set.of();
        }
        String[] peers = property.split(",", -1);
        if (peers.length > 64) {
            throw new IllegalArgumentException("Configure at most 64 allowed peer addresses.");
        }
        return Arrays.stream(peers).map(String::trim).map(InetAddress::ofLiteral)
                .collect(Collectors.toUnmodifiableSet());
    }

    public static void main(String[] args) throws IOException {
        if (args.length == 1 && "--help".equals(args[0])) {
            printUsage();
            return;
        }

        Configuration config;
        Set<InetAddress> peers;
        DurableTaskResults durableResults;
        try {
            config = Configuration.fromArguments(args);
            peers = allowedPeers(System.getProperty("cybershield.allowedPeers"));
            String resultPath = System.getProperty("cybershield.durableResultsDirectory");
            durableResults = resultPath == null ? null : new DurableTaskResults(java.nio.file.Path.of(resultPath),
                    readIntegerProperty("cybershield.durableResultsLimit", 10_000));
        } catch (IllegalArgumentException | IOException failure) {
            configurationError(failure.getMessage());
            return;
        }

        InetSocketAddress endpoint = config.endpoint();
        String bindAddress = endpoint.getHostString();
        int port = endpoint.getPort();
        int readTimeoutMs = config.readTimeoutMs();
        int maxSessions = config.maxSessions();
        System.out.println(
                "CyberShield - Multi-Task Worker Server");

        System.out.println(
                "Muhammad Hamza Naseer - 247121");

        System.out.println(
                "Sultan Majeed - 247187");

        System.out.println("\nWorker Configuration");

        System.out.println(
                "Bind address: " + bindAddress);

        System.out.println(
                "Port: " + port);

        System.out.println(
                "Read timeout: "
                + readTimeoutMs + " ms");

        System.out.println(
                "Maximum sessions: "
                + maxSessions);

        System.out.println(
                "Worker mode: "
                + (maxSessions == 1
                        ? "Single session"
                        : "Persistent"));

        int acceptedSessions = 0;
        var accounting = new SessionAccounting();

        long completedTasks = 0;

        AtomicBoolean busy = new AtomicBoolean();
        int healthPort = config.healthPort();
        try (var sessionTimer = new ScheduledThreadPoolExecutor(1);
                ServerSocket server = new ServerSocket(port, config.connectionBacklog(), endpoint.getAddress());
                WorkerHealth.Listener health = healthPort == 0 ? null : new WorkerHealth.Listener(
                        new InetSocketAddress(endpoint.getAddress(), healthPort), busy)) {
            sessionTimer.setRemoveOnCancelPolicy(true);
            System.out.println("CS_WORKER_ADMISSION_V1 active=1 requested_backlog=" + config.connectionBacklog()
                    + " session_limit=" + maxSessions + " idle_ms=" + readTimeoutMs + " duration_ms="
                    + config.sessionTimeoutMs());
            if (health != null) {
                System.out.println("Health endpoint: " + WorkerExchange.endpointLabel(
                        new InetSocketAddress(endpoint.getAddress(), healthPort)));
            }

            while (acceptedSessions < maxSessions) {

                System.out.println(
                        "\nWaiting for coordinator on "
                        + bindAddress + ":"
                        + server.getLocalPort());

                System.out.println(
                        "Next session: "
                        + (acceptedSessions + 1)
                        + "/" + maxSessions);

                Socket acceptedConnection =
                        server.accept();
                var deadline = new WorkerSessionDeadline(acceptedConnection, config.sessionTimeoutMs(), sessionTimer);

                busy.set(true);
                acceptedSessions++;
                accounting.record(acceptedSessions, SessionOutcome.ACCEPTED, 0);

                System.out.println(
                        "\nSession "
                        + acceptedSessions
                        + " started.");

                try (Socket connection = acceptedConnection; deadline) {

                    if (!peers.isEmpty() && !peers.contains(connection.getInetAddress())) {
                        throw new WorkerProtocol.Violation(WorkerProtocol.Problem.PEER_DENIED,
                                "Coordinator address is outside the configured peer list.", null);
                    }
                    int tasks =
                            processSession(
                                    connection,
                                    readTimeoutMs, deadline, durableResults);
                    deadline.check();

                    completedTasks += tasks;

                    accounting.record(acceptedSessions, SessionOutcome.COMPLETED, tasks);

                    System.out.println(
                            "Session "
                            + acceptedSessions
                            + " completed successfully.");

                } catch (IOException exception) {
                    SessionOutcome outcome;
                    if (deadline.expired() || exception instanceof WorkerSessionDeadline.Expired) {
                        outcome = SessionOutcome.EXPIRED;
                        System.err.println("Absolute worker session deadline exceeded in session " + acceptedSessions
                                + " (" + config.sessionTimeoutMs() + " ms).");
                    } else if (exception instanceof SocketTimeoutException) {
                        outcome = SessionOutcome.IDLE_TIMEOUT;
                        System.err.println("\nWorker read timeout exceeded.");
                        System.err.println("Configured timeout: " + readTimeoutMs + " ms");
                        System.err.println("Coordinator did not provide data within the configured read timeout.");
                        System.err.println("Worker session terminated.");
                    } else if (exception instanceof WorkerProtocol.Violation || exception instanceof EOFException) {
                        var problem = exception instanceof WorkerProtocol.Violation violation
                                ? violation.problem : WorkerProtocol.Problem.TRUNCATED;
                        outcome = problem == WorkerProtocol.Problem.PEER_DENIED ? SessionOutcome.DENIED : SessionOutcome.INVALID;
                        System.err.println("Protocol violation " + problem + " in session " + acceptedSessions
                                + ": " + exception.getMessage());
                    } else {
                        outcome = SessionOutcome.TRANSPORT_FAILURE;
                        System.err.println("Session " + acceptedSessions + " failed: " + exception.getMessage());
                    }
                    accounting.record(acceptedSessions, outcome, 0);
                } finally {
                    busy.set(acceptedSessions == maxSessions);
                }

                if (acceptedSessions < maxSessions) {

                    System.out.println(
                            "Worker remains available"
                            + " for the next coordinator.");
                }
            }
        }

        int successfulSessions = accounting.count(SessionOutcome.COMPLETED);
        int failedSessions = acceptedSessions - successfulSessions;
        System.out.println("CS_WORKER_ADMISSION_CLOSED_V1 accepted=" + acceptedSessions + " reason=SESSION_LIMIT");
        System.out.println(accounting.summary());
        System.out.println(
                "\n====================================");

        System.out.println(
                " WORKER SESSION SUMMARY");

        System.out.println(
                "====================================");

        System.out.println(
                "Accepted sessions   : "
                + acceptedSessions);

        System.out.println(
                "Successful sessions : "
                + successfulSessions);

        System.out.println(
                "Failed sessions     : "
                + failedSessions);

        System.out.println(
                "Tasks in successful sessions: "
                + completedTasks);

        if (failedSessions > 0) {

            System.out.println(
                    "Overall result: COMPLETED WITH FAILURES");

            System.exit(1);

        } else {

            System.out.println(
                    "Overall result: ALL SESSIONS SUCCESSFUL");
        }

        System.out.println("Worker finished.");
    }
}
