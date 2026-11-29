package cybershield;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

public class WorkerServer {

    private static void printUsage() {
        System.out.println(
                "Usage: java -cp out cybershield.WorkerServer"
                + " [bind-address] [port]");
        System.out.println("Defaults: 127.0.0.1 5000");
    }

    public static void main(String[] args) throws IOException {
        String bindAddress = "127.0.0.1";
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
            bindAddress = args[0].trim();

            if (bindAddress.isEmpty()) {
                System.out.println("Bind address cannot be empty.");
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
                new InetSocketAddress(bindAddress, port);

        if (endpoint.isUnresolved()) {
            System.out.println(
                    "Cannot resolve bind address: " + bindAddress);
            return;
        }

        System.out.println("CyberShield - Multi-Task Worker Server");
        System.out.println("Muhammad Hamza Naseer - 247121");
        System.out.println("Sultan Majeed - 247187");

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

                connection.setSoTimeout(10000);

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
            }
        }

        System.out.println("Worker finished.");
    }
}