package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class MultiWorkerCoordinator {

    private static void printUsage() {
        System.out.println(
                "Usage: java -cp out cybershield.MultiWorkerCoordinator"
                + " [host1 port1 host2 port2 host3 port3]");
        System.out.println(
                "Defaults: 127.0.0.1 5001"
                + " 127.0.0.1 5002 127.0.0.1 5003");
    }

    private static InetSocketAddress[] parseEndpoints(String[] args) {
        if (args.length != 0 && args.length != 6) {
            throw new IllegalArgumentException(
                    "Supply either no arguments or three host-port pairs.");
        }

        InetSocketAddress[] endpoints = new InetSocketAddress[3];

        for (int index = 0; index < endpoints.length; index++) {
            String host = args.length == 0
                    ? "127.0.0.1"
                    : args[index * 2].trim();

            if (host.isEmpty()) {
                throw new IllegalArgumentException(
                        "Worker " + (index + 1) + " host cannot be empty.");
            }

            int port = 5001 + index;

            if (args.length == 6) {
                try {
                    port = Integer.parseInt(args[index * 2 + 1]);
                } catch (NumberFormatException exception) {
                    throw new IllegalArgumentException(
                            "Worker " + (index + 1)
                            + " port must be an integer between 1 and 65535.");
                }
            }

            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException(
                        "Worker " + (index + 1)
                        + " port must be an integer between 1 and 65535.");
            }

            InetSocketAddress endpoint =
                    new InetSocketAddress(host, port);

            if (endpoint.isUnresolved()) {
                throw new IllegalArgumentException(
                        "Cannot resolve worker host: " + host);
            }

            // Each worker accepts only one connection per execution.
            for (int previous = 0; previous < index; previous++) {
                if (endpoint.equals(endpoints[previous])) {
                    throw new IllegalArgumentException(
                            "Each worker must have a distinct endpoint.");
                }
            }

            endpoints[index] = endpoint;
        }

        return endpoints;
    }

    private static String endpointLabel(InetSocketAddress endpoint) {
        String host = endpoint.getHostString();

        // Brackets make IPv6 addresses easier to distinguish from ports.
        if (host.contains(":") && !host.startsWith("[")) {
            host = "[" + host + "]";
        }

        return host + ":" + endpoint.getPort();
    }

    private static int executeRemote(
            InetSocketAddress endpoint,
            int size,
            int steps,
            int scenario) throws IOException {

        try (Socket connection = new Socket()) {
            connection.connect(endpoint, 5000);
            connection.setSoTimeout(10000);

            try (DataInputStream input = new DataInputStream(
                        connection.getInputStream());
                    DataOutputStream output = new DataOutputStream(
                        connection.getOutputStream())) {

                // One independent task batch per worker connection.
                output.writeInt(1);
                output.writeInt(1);
                output.writeInt(size);
                output.writeInt(steps);
                output.writeInt(scenario);
                output.flush();

                int returnedTaskId = input.readInt();
                int result = input.readInt();

                if (returnedTaskId != 1) {
                    throw new IOException(
                            "Unexpected task ID: " + returnedTaskId);
                }

                if (result < 0 || result > size) {
                    throw new IOException(
                            "Invalid compromised total: " + result);
                }

                return result;
            }
        }
    }

    public static void main(String[] args)
            throws InterruptedException {

        if (args.length == 1 && "--help".equals(args[0])) {
            printUsage();
            return;
        }

        final InetSocketAddress[] endpoints;

        try {
            endpoints = parseEndpoints(args);
        } catch (IllegalArgumentException exception) {
            System.err.println("Configuration error: " + exception.getMessage());
            printUsage();
            System.exit(2);
            return;
        }

        int size = 100;
        int steps = 99;

        int[] scenarios = {
            NetworkFactory.NO_DEFENCE,
            NetworkFactory.ISOLATION,
            NetworkFactory.PROTECTION
        };

        String[] names = {
            "No defence",
            "Isolate Computer 1",
            "Protect Computer 51"
        };

        int[] expectedTotals = {100, 1, 50};
        int[] localResults = new int[scenarios.length];
        int[] remoteResults = {-1, -1, -1};

        Throwable[] failures = new Throwable[scenarios.length];
        Thread[] requests = new Thread[scenarios.length];

        System.out.println("CyberShield - Multi-Worker Coordinator");
        System.out.println("Muhammad Hamza Naseer - 247121");
        System.out.println("Sultan Majeed - 247187");

        System.out.println("\nWorker endpoints: " + endpoints.length);
        System.out.println("Computers per task: " + size);
        System.out.println("Steps per task: " + steps);

        for (int index = 0; index < endpoints.length; index++) {
            System.out.println(
                    "Worker " + (index + 1) + ": "
                    + endpointLabel(endpoints[index])
                    + " -> " + names[index]);
        }

        // Calculate independent local references before dispatch.
        for (int index = 0; index < scenarios.length; index++) {
            Network network =
                    NetworkFactory.createChainScenario(
                            size, scenarios[index]);

            ScenarioTask task = new ScenarioTask(network, steps);
            task.run();

            localResults[index] = task.getCompromisedCount();

            if (localResults[index] != expectedTotals[index]) {
                throw new AssertionError(
                        "Unexpected local result for " + names[index]);
            }
        }

        // Each thread owns one connection and one result slot.
        for (int index = 0; index < requests.length; index++) {
            final int taskIndex = index;

            requests[index] = new Thread(() -> {
                try {
                    remoteResults[taskIndex] = executeRemote(
                            endpoints[taskIndex],
                            size,
                            steps,
                            scenarios[taskIndex]);
                } catch (Exception exception) {
                    failures[taskIndex] = exception;
                }
            }, "WorkerRequest-" + (index + 1));

            requests[index].setUncaughtExceptionHandler(
                    (thread, failure) -> failures[taskIndex] = failure);
        }

        System.out.println(
                "\nDispatching tasks to three worker endpoints...");

        int started = 0;
        boolean interrupted = false;

        try {
            for (Thread request : requests) {
                request.start();
                started++;
            }
        } finally {
            // Finish joining every started request even after interruption.
            for (int index = 0; index < started; index++) {
                boolean joined = false;

                while (!joined) {
                    try {
                        requests[index].join();
                        joined = true;
                    } catch (InterruptedException exception) {
                        interrupted = true;
                    }
                }
            }

            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }

        if (interrupted) {
            throw new InterruptedException(
                    "Coordinator interrupted while waiting for workers.");
        }

        boolean anyFailure = false;

        for (int index = 0; index < failures.length; index++) {
            if (failures[index] != null) {
                anyFailure = true;

                System.err.println(
                        "Worker at " + endpointLabel(endpoints[index])
                        + " failed: " + failures[index]);
            }
        }

        if (anyFailure) {
            throw new IllegalStateException(
                    "One or more worker requests failed."
                    + " No successful comparison is reported.");
        }

        System.out.printf(
                "%n%-22s %-24s %8s %8s %7s%n",
                "Scenario", "Endpoint", "Local", "Worker", "Match");

        boolean allMatch = true;

        for (int index = 0; index < scenarios.length; index++) {
            boolean matches =
                    localResults[index] == remoteResults[index];

            System.out.printf(
                    "%-22s %-24s %8d %8d %7s%n",
                    names[index],
                    endpointLabel(endpoints[index]),
                    localResults[index],
                    remoteResults[index],
                    matches ? "YES" : "NO");

            if (!matches) {
                allMatch = false;
            }
        }

        if (!allMatch) {
            throw new AssertionError(
                    "One or more worker totals differ from local results.");
        }

        System.out.println(
                "\nAll 3 worker totals match local execution.");
        System.out.println(
                "Three independent connections were dispatched concurrently.");
    }
}