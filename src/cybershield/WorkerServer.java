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

    private static final String DEFAULT_BIND_ADDRESS = "127.0.0.1";
    private static final int DEFAULT_PORT = 5000;
    private static final int DEFAULT_READ_TIMEOUT_MS = 10000;

    private static void printUsage() {
        System.out.println(
                "Usage: java -cp out cybershield.WorkerServer"
                + " [bind-address] [port] [read-timeout-ms]");

        System.out.println(
                "Defaults: 127.0.0.1 5000 10000");

        System.out.println(
                "Read timeout must be a positive integer"
                + " in milliseconds.");
    }

    private static void configurationError(String message) {
        System.err.println("Configuration error: " + message);
        printUsage();
        System.exit(2);
    }

    public static void main(String[] args) throws IOException {

        String bindAddress = DEFAULT_BIND_ADDRESS;
        int port = DEFAULT_PORT;
        int readTimeoutMs = DEFAULT_READ_TIMEOUT_MS;

        if (args.length == 1 && "--help".equals(args[0])) {
            printUsage();
            return;
        }

        if (args.length > 3) {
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

        if (args.length >= 2) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException exception) {
                configurationError(
                        "Port must be an integer between 1 and 65535.");
                return;
            }

            if (port < 1 || port > 65535) {
                configurationError(
                        "Port must be an integer between 1 and 65535.");
                return;
            }
        }

        if (args.length == 3) {
            try {
                readTimeoutMs = Integer.parseInt(args[2]);
            } catch (NumberFormatException exception) {
                configurationError(
                        "Read timeout must be a positive integer.");
                return;
            }

            if (readTimeoutMs <= 0) {
                configurationError(
                        "Read timeout must be greater than zero.");
                return;
            }
        }

        InetSocketAddress endpoint =
                new InetSocketAddress(bindAddress, port);

        if (endpoint.isUnresolved()) {
            configurationError(
                    "Cannot resolve bind address: " + bindAddress);
            return;
        }

        System.out.println(
                "CyberShield - Multi-Task Worker Server");
        System.out.println(
                "Muhammad Hamza Naseer - 247121");
        System.out.println(
                "Sultan Majeed - 247187");

        System.out.println("\nWorker Configuration");
        System.out.println("Bind address: " + bindAddress);
        System.out.println("Port: " + port);
        System.out.println(
                "Read timeout: " + readTimeoutMs + " ms");

        try (ServerSocket server = new ServerSocket()) {

            server.bind(endpoint);

            System.out.println(
                    "\nWaiting for coordinator on "
                    + bindAddress + ":" + server.getLocalPort());

            try (Socket connection = server.accept();
                    DataInputStream input = new DataInputStream(
                            connection.getInputStream());
                    DataOutputStream output = new DataOutputStream(
                            connection.getOutputStream())) {

                connection.setSoTimeout(readTimeoutMs);

                System.out.println(
                        "Coordinator connected: "
                        + connection.getRemoteSocketAddress());

                // The first integer declares the number of tasks.
                int taskCount = input.readInt();

                if (taskCount < 1 || taskCount > 100) {
                    throw new IOException(
                            "Task count must be between 1 and 100.");
                }

                System.out.println("Tasks expected: " + taskCount);

                for (int index = 0; index < taskCount; index++) {

                    int taskId = input.readInt();
                    int size = input.readInt();
                    int steps = input.readInt();
                    int scenario = input.readInt();

                    // Require consecutive IDs within this batch.
                    if (taskId != index + 1
                            || size < 3 || size > 1000
                            || steps < 0 || steps > 1000
                            || scenario < NetworkFactory.NO_DEFENCE
                            || scenario > NetworkFactory.PROTECTION) {

                        throw new IOException(
                                "Invalid parameters for task " + taskId);
                    }

                    System.out.println(
                            "Received task " + taskId
                            + ": computers=" + size
                            + ", steps=" + steps
                            + ", scenario=" + scenario);

                    Network network =
                            NetworkFactory.createChainScenario(
                                    size, scenario);

                    ScenarioTask task =
                            new ScenarioTask(network, steps);

                    task.run();

                    int result = task.getCompromisedCount();

                    output.writeInt(taskId);
                    output.writeInt(result);
                    output.flush();

                    System.out.println(
                            "Sent task " + taskId
                            + " result: " + result + " compromised.");
                }

                System.out.println("All declared tasks processed.");

            } catch (SocketTimeoutException exception) {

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

                System.exit(1);
            }
        }

        System.out.println("Worker finished.");
    }
}