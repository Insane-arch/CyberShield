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

    private static int executeRemote(
            String host, int port, int size, int steps, int scenario)
            throws IOException {

        try (Socket connection = new Socket()) {
            connection.connect(
                    new InetSocketAddress(host, port), 5000);
            connection.setSoTimeout(10000);

            try (DataInputStream input = new DataInputStream(
                        connection.getInputStream());
                    DataOutputStream output = new DataOutputStream(
                        connection.getOutputStream())) {

                // Each worker receives one independent batch.
                output.writeInt(1);

                // Task IDs start at 1 within each connection.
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

        if (args.length != 0) {
            System.out.println(
                    "Usage: java -cp out"
                    + " cybershield.MultiWorkerCoordinator");
            return;
        }

        String host = "127.0.0.1";
        int size = 100;
        int steps = 99;

        int[] ports = {5001, 5002, 5003};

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

        System.out.println("\nWorker host: " + host);
        System.out.println("Worker processes: " + ports.length);
        System.out.println("Computers per task: " + size);
        System.out.println("Steps per task: " + steps);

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
                            host,
                            ports[taskIndex],
                            size,
                            steps,
                            scenarios[taskIndex]);
                } catch (Exception exception) {
                    failures[taskIndex] = exception;
                }
            }, "WorkerRequest-" + ports[index]);

            requests[index].setUncaughtExceptionHandler(
                    (thread, failure) -> failures[taskIndex] = failure);
        }

        System.out.println(
                "\nDispatching tasks to three worker processes...");

        // Start every request before waiting for results.
        int started = 0;
        boolean interrupted = false;

        try {
            for (Thread request : requests) {
                request.start();
                started++;
            }
        } finally {
            // Wait for every started request, even if main is interrupted.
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

        // Read result and failure slots only after joining all threads.
        boolean anyFailure = false;

        for (int index = 0; index < failures.length; index++) {
            if (failures[index] != null) {
                anyFailure = true;

                System.err.println(
                        "Worker on port " + ports[index]
                        + " failed: " + failures[index]);
            }
        }

        if (anyFailure) {
            throw new IllegalStateException(
                    "One or more worker requests failed."
                    + " No successful comparison is reported.");
        }

        System.out.printf(
                "%n%-22s %6s %10s %10s %8s%n",
                "Scenario", "Port", "Local", "Worker", "Match");

        boolean allMatch = true;

        for (int index = 0; index < scenarios.length; index++) {
            boolean matches =
                    localResults[index] == remoteResults[index];

            System.out.printf(
                    "%-22s %6d %10d %10d %8s%n",
                    names[index],
                    ports[index],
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
        System.out.println(
                "This run uses separate processes on one computer.");
    }
}