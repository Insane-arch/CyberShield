package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;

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

    private static void printUsage() {

        System.out.println(
                "Usage: java -cp out cybershield.WorkerServer"
                + " [bind-address] [port]"
                + " [read-timeout-ms] [max-sessions]");

        System.out.println(
                "Defaults: 127.0.0.1 5000 10000 1");

        System.out.println(
                "Read timeout must be a positive integer"
                + " in milliseconds.");

        System.out.println(
                "Maximum sessions must be a positive integer.");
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

    private static int processSession(
            Socket connection,
            int readTimeoutMs) throws IOException {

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

            // The first integer declares the number of tasks.

            int taskCount = input.readInt();

            if (taskCount < 1 || taskCount > 100) {

                throw new IOException(
                        "Task count must be between 1 and 100.");
            }

            System.out.println(
                    "Tasks expected: " + taskCount);

            for (int index = 0;
                    index < taskCount;
                    index++) {

                int taskId = input.readInt();
                int size = input.readInt();
                int steps = input.readInt();
                int scenario = input.readInt();

                // Require consecutive task IDs within a batch.

                if (taskId != index + 1
                        || size < 3
                        || size > 1000
                        || steps < 0
                        || steps > 1000
                        || scenario < NetworkFactory.NO_DEFENCE
                        || scenario > NetworkFactory.PROTECTION) {

                    throw new IOException(
                            "Invalid parameters for task "
                            + taskId);
                }

                System.out.println(
                        "Received task " + taskId
                        + ": computers=" + size
                        + ", steps=" + steps
                        + ", scenario=" + scenario);

                Network network =
                        NetworkFactory.createChainScenario(
                                size,
                                scenario);

                ScenarioTask task =
                        new ScenarioTask(network, steps);

                task.run();

                int result =
                        task.getCompromisedCount();

                output.writeInt(taskId);
                output.writeInt(result);
                output.flush();

                System.out.println(
                        "Sent task " + taskId
                        + " result: " + result
                        + " compromised.");
            }

            System.out.println(
                    "All declared tasks processed.");

            return taskCount;
        }
    }

    public static void main(String[] args)
            throws IOException {

        String bindAddress = DEFAULT_BIND_ADDRESS;

        int port = DEFAULT_PORT;

        int readTimeoutMs =
                DEFAULT_READ_TIMEOUT_MS;

        int maxSessions =
                DEFAULT_MAX_SESSIONS;

        if (args.length == 1
                && "--help".equals(args[0])) {

            printUsage();
            return;
        }

        if (args.length > 4) {

            configurationError("Too many arguments.");
            return;
        }

        if (args.length >= 1) {

            bindAddress = args[0].trim();

            if (bindAddress.isEmpty()) {

                configurationError(
                        "Bind address cannot be empty.");

                return;
            }
        }

        try {

            if (args.length >= 2) {

                port = parsePositiveInteger(
                        args[1],
                        "Port");

                if (port > 65535) {

                    throw new IllegalArgumentException(
                            "Port must be between 1 and 65535.");
                }
            }

            if (args.length >= 3) {

                readTimeoutMs =
                        parsePositiveInteger(
                                args[2],
                                "Read timeout");
            }

            if (args.length >= 4) {

                maxSessions =
                        parsePositiveInteger(
                                args[3],
                                "Maximum sessions");
            }

        } catch (IllegalArgumentException exception) {

            configurationError(
                    exception.getMessage());

            return;
        }

        InetSocketAddress endpoint =
                new InetSocketAddress(
                        bindAddress,
                        port);

        if (endpoint.isUnresolved()) {

            configurationError(
                    "Cannot resolve bind address: "
                    + bindAddress);

            return;
        }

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
        int successfulSessions = 0;
        int failedSessions = 0;

        long completedTasks = 0;

        try (ServerSocket server = new ServerSocket()) {

            server.bind(endpoint);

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

                acceptedSessions++;

                System.out.println(
                        "\nSession "
                        + acceptedSessions
                        + " started.");

                try (Socket connection =
                        acceptedConnection) {

                    int tasks =
                            processSession(
                                    connection,
                                    readTimeoutMs);

                    completedTasks += tasks;

                    successfulSessions++;

                    System.out.println(
                            "Session "
                            + acceptedSessions
                            + " completed successfully.");

                } catch (SocketTimeoutException exception) {

                    failedSessions++;

                    System.err.println(
                            "\nWorker read timeout exceeded.");

                    System.err.println(
                            "Configured timeout: "
                            + readTimeoutMs + " ms");

                    System.err.println(
                            "Coordinator did not provide data"
                            + " within the configured read timeout.");

                    System.err.println(
                            "Worker session terminated.");

                } catch (IOException exception) {

                    failedSessions++;

                    System.err.println(
                            "Session "
                            + acceptedSessions
                            + " failed: "
                            + exception.getMessage());
                }

                if (acceptedSessions < maxSessions) {

                    System.out.println(
                            "Worker remains available"
                            + " for the next coordinator.");
                }
            }
        }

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