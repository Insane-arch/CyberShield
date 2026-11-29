package cybershieldmpi;

import cybershield.Network;
import cybershield.NetworkFactory;
import cybershield.ScenarioTask;
import mpi.MPI;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class MultiRankSimulation {

    private static final int TASK_TAG = 100;
    private static final int RESULT_TAG = 200;

    private static int runSimulation(
            int size, int steps, int scenario) {

        Network network =
                NetworkFactory.createChainScenario(size, scenario);

        ScenarioTask task = new ScenarioTask(network, steps);
        task.run();

        return task.getCompromisedCount();
    }

    private static void runCoordinator() throws Exception {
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
        int[] workerTotals = new int[3];
        int[] returnedTaskIds = new int[3];

        System.out.println("CyberShield - MPJ Multi-Rank Simulation");
        System.out.println("Muhammad Hamza Naseer - 247121");
        System.out.println("Sultan Majeed - 247187");

        System.out.println("\nCoordinator rank: 0");
        System.out.println("Worker ranks: 1, 2, 3");
        System.out.println("Computers per task: " + size);
        System.out.println("Steps per task: " + steps);

        // Dispatch every task before collecting any results.
        for (int index = 0; index < scenarios.length; index++) {
            int workerRank = index + 1;

            int[] taskData = {
                workerRank,
                size,
                steps,
                scenarios[index]
            };

            MPI.COMM_WORLD.Send(
                    taskData, 0, taskData.length,
                    MPI.INT, workerRank, TASK_TAG);
        }

        // Receive all responses before checking their contents.
        for (int index = 0; index < scenarios.length; index++) {
            int workerRank = index + 1;
            int[] resultData = new int[2];

            MPI.COMM_WORLD.Recv(
                    resultData, 0, resultData.length,
                    MPI.INT, workerRank, RESULT_TAG);

            returnedTaskIds[index] = resultData[0];
            workerTotals[index] = resultData[1];
        }

        System.out.printf(
                "%n%-22s %6s %8s %8s %9s %7s%n",
                "Scenario", "Rank", "Local", "Worker",
                "Expected", "Check");

        boolean allPassed = true;

        for (int index = 0; index < scenarios.length; index++) {
            int localTotal =
                    runSimulation(size, steps, scenarios[index]);

            boolean passed =
                    returnedTaskIds[index] == index + 1
                    && workerTotals[index] >= 0
                    && workerTotals[index] <= size
                    && localTotal == expectedTotals[index]
                    && workerTotals[index] == localTotal;

            System.out.printf(
                    "%-22s %6d %8d %8d %9d %7s%n",
                    names[index],
                    index + 1,
                    localTotal,
                    workerTotals[index],
                    expectedTotals[index],
                    passed ? "PASS" : "FAIL");

            if (!passed) {
                allPassed = false;
            }
        }

        if (!allPassed) {
            throw new AssertionError(
                    "One or more MPJ worker results failed verification.");
        }

        System.out.println(
                "\nAll 3 MPJ worker results match local and expected totals.");
        System.out.println(
                "Execution mode: local multicore; no speedup measured.");
    }

    private static void runWorker() throws Exception {
        int[] taskData = new int[4];

        MPI.COMM_WORLD.Recv(
                taskData, 0, taskData.length,
                MPI.INT, 0, TASK_TAG);

        int total = runSimulation(
                taskData[1], taskData[2], taskData[3]);

        int[] resultData = {
            taskData[0],
            total
        };

        MPI.COMM_WORLD.Send(
                resultData, 0, resultData.length,
                MPI.INT, 0, RESULT_TAG);
    }

    public static void main(String[] args) throws Exception {
        MPI.Init(args);

        try {
            int rank = MPI.COMM_WORLD.Rank();
            int rankCount = MPI.COMM_WORLD.Size();

            if (rankCount != 4) {
                if (rank == 0) {
                    System.out.println(
                            "This demonstration requires exactly 4 ranks.");
                    System.out.println("Run with -np 4.");
                }

                return;
            }

            if (rank == 0) {
                runCoordinator();
            } else {
                runWorker();
            }
        } finally {
            MPI.Finalize();
        }
    }
}