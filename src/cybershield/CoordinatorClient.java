package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

public class CoordinatorClient {

    private static void printUsage() {
        System.out.println(
                "Usage: java -cp out cybershield.CoordinatorClient"
                + " [worker-host] [port]");
        System.out.println("Defaults: 127.0.0.1 5000");
    }

    public static void main(String[] args) throws IOException {
        String workerHost = "127.0.0.1";
        int port = 5000;

        if (args.length == 1 && "--help".equals(args[0])) {
            printUsage();
            return;
        }

        if (args.length > 2) {
            printUsage();
            return;
        }

        if (args.length >= 1) {
            workerHost = args[0].trim();

            if (workerHost.isEmpty()) {
                System.out.println("Worker host cannot be empty.");
                return;
            }
        }

        if (args.length == 2) {
            try {
                port = Integer.parseInt(args[1]);
            } catch (NumberFormatException exception) {
                System.out.println(
                        "Port must be an integer between 1 and 65535.");
                return;
            }

            if (port < 1 || port > 65535) {
                System.out.println(
                        "Port must be an integer between 1 and 65535.");
                return;
            }
        }

        InetSocketAddress endpoint =
                new InetSocketAddress(workerHost, port);

        if (endpoint.isUnresolved()) {
            System.out.println(
                    "Cannot resolve worker host: " + workerHost);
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
        int[] workerResults = new int[scenarios.length];

        System.out.println("CyberShield - Multi-Task Coordinator");
        System.out.println("Muhammad Hamza Naseer - 247121");
        System.out.println("Sultan Majeed - 247187");

        System.out.println(
                "\nWorker endpoint: " + workerHost + ":" + port);
        System.out.println("Computers: " + size);
        System.out.println("Steps: " + steps);
        System.out.println("Tasks: " + scenarios.length);

        // Prepare local references before opening the connection.
        for (int index = 0; index < scenarios.length; index++) {
            Network network =
                    NetworkFactory.createChainScenario(
                            size, scenarios[index]);

            ScenarioTask localTask =
                    new ScenarioTask(network, steps);
            localTask.run();

            localResults[index] = localTask.getCompromisedCount();

            if (localResults[index] != expectedTotals[index]) {
                throw new AssertionError(
                        "Unexpected local result for " + names[index]);
            }
        }

        try (Socket connection = new Socket()) {
            connection.connect(endpoint, 5000);
            connection.setSoTimeout(10000);

            try (DataInputStream input = new DataInputStream(
                        connection.getInputStream());
                    DataOutputStream output = new DataOutputStream(
                        connection.getOutputStream())) {

                output.writeInt(scenarios.length);
                output.flush();

                for (int index = 0; index < scenarios.length; index++) {
                    int taskId = index + 1;

                    output.writeInt(taskId);
                    output.writeInt(size);
                    output.writeInt(steps);
                    output.writeInt(scenarios[index]);
                    output.flush();

                    // Read each response before sending the next task.
                    int returnedTaskId = input.readInt();
                    int workerResult = input.readInt();

                    if (returnedTaskId != taskId) {
                        throw new IOException(
                                "Expected task " + taskId
                                + " but received " + returnedTaskId);
                    }

                    if (workerResult < 0 || workerResult > size) {
                        throw new IOException(
                                "Invalid compromised count for task "
                                + taskId);
                    }

                    workerResults[index] = workerResult;
                }
            }
        }

        System.out.printf(
                "%n%-22s %10s %10s %8s%n",
                "Scenario", "Local", "Worker", "Match");

        boolean allMatch = true;

        for (int index = 0; index < scenarios.length; index++) {
            boolean matches =
                    localResults[index] == workerResults[index];

            System.out.printf(
                    "%-22s %10d %10d %8s%n",
                    names[index],
                    localResults[index],
                    workerResults[index],
                    matches ? "YES" : "NO");

            if (!matches) {
                allMatch = false;
            }
        }

        if (!allMatch) {
            throw new AssertionError(
                    "One or more worker results differ"
                    + " from local execution.");
        }

        System.out.println(
                "\nAll 3 task totals match over one TCP connection.");
    }
}