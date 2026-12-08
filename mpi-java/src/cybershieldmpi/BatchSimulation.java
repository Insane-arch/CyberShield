package cybershieldmpi;

import cybershield.Network;
import cybershield.NetworkFactory;
import cybershield.ScenarioTask;
import mpi.MPI;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class BatchSimulation {

    private static int[] readConfiguration(String[] args) {
        if (args.length == 0) {
            return new int[] {1, 100, 99, 12};
        }
        if (args.length != 3) {
            throw new IllegalArgumentException("Use no arguments or three: computers steps tasks.");
        }
        int size = Integer.parseInt(args[0]);
        int steps = Integer.parseInt(args[1]);
        int tasks = Integer.parseInt(args[2]);
        if (size < 3 || size > 1000 || steps < 0 || steps > 1000 || tasks < 1 || tasks > 100) {
            throw new IllegalArgumentException("Use 3 to 1000 computers, 0 to 1000 steps, and 1 to 100 tasks.");
        }
        return new int[] {1, size, steps, tasks};
    }

    private static int scenarioForTask(int taskId) {
        switch (taskId % 3) {
            case 0:
                return NetworkFactory.NO_DEFENCE;
            case 1:
                return NetworkFactory.ISOLATION;
            default:
                return NetworkFactory.PROTECTION;
        }
    }

    private static String scenarioName(int scenario) {
        switch (scenario) {
            case NetworkFactory.NO_DEFENCE:
                return "No defence";
            case NetworkFactory.ISOLATION:
                return "Isolation";
            case NetworkFactory.PROTECTION:
                return "Protection";
            default:
                throw new IllegalArgumentException("Unknown scenario.");
        }
    }

    private static int expectedTotal(
            int size, int steps, int scenario) {

        switch (scenario) {
            case NetworkFactory.NO_DEFENCE:
                return Math.min(size, steps + 1);
            case NetworkFactory.ISOLATION:
                return 1;
            case NetworkFactory.PROTECTION:
                return Math.min(size / 2, steps + 1);
            default:
                throw new IllegalArgumentException("Unknown scenario.");
        }
    }

    private static int runSimulation(
            int size, int steps, int scenario) {

        Network network =
                NetworkFactory.createChainScenario(size, scenario);

        ScenarioTask task = new ScenarioTask(network, steps);
        task.run();

        return task.getCompromisedCount();
    }

    public static void main(String[] args) throws Exception {
        String[] applicationArgs = MPI.Init(args);

        try {
            int rank = MPI.COMM_WORLD.Rank();
            int rankCount = MPI.COMM_WORLD.Size();

            if (rankCount < 1 || rankCount > 12) {
                if (rank == 0) {
                    System.out.println("Use between 1 and 12 ranks.");
                }
                return;
            }

            // Status, computers, steps, task count.
            int[] configuration = new int[4];

            if (rank == 0) {
                System.out.println("CyberShield - MPJ Batch Simulation");
                System.out.println("Muhammad Hamza Naseer - 247121");
                System.out.println("Sultan Majeed - 247187");

                try {
                    configuration = readConfiguration(applicationArgs);
                } catch (IllegalArgumentException failure) {
                    System.err.println("Configuration error: " + failure.getMessage());
                }
            }

            MPI.COMM_WORLD.Bcast(
                    configuration, 0, configuration.length, MPI.INT, 0);

            if (configuration[0] == 0) {
                return;
            }

            int size = configuration[1];
            int steps = configuration[2];
            int taskCount = configuration[3];

            // Divide tasks into contiguous blocks.
            // The first remainder ranks receive one additional task.
            int[] taskCounts = new int[rankCount];
            int[] taskOffsets = new int[rankCount];
            int[] resultCounts = new int[rankCount];
            int[] resultOffsets = new int[rankCount];

            int nextOffset = 0;

            for (int owner = 0; owner < rankCount; owner++) {
                taskCounts[owner] = taskCount / rankCount;

                if (owner < taskCount % rankCount) {
                    taskCounts[owner]++;
                }

                taskOffsets[owner] = nextOffset;
                resultCounts[owner] = taskCounts[owner] * 2;
                resultOffsets[owner] = nextOffset * 2;

                nextOffset += taskCounts[owner];
            }

            int[] allTaskIds = new int[taskCount];

            if (rank == 0) {
                for (int taskId = 0; taskId < taskCount; taskId++) {
                    allTaskIds[taskId] = taskId;
                }

                System.out.println("\nRanks: " + rankCount);
                System.out.println("Simulation tasks: " + taskCount);
                System.out.println("Computers per task: " + size);
                System.out.println("Steps per task: " + steps);
                System.out.println("Task allocation:");

                for (int owner = 0; owner < rankCount; owner++) {
                    System.out.println(
                            "Rank " + owner + ": "
                            + taskCounts[owner] + " tasks");
                }
            }

            int[] localTaskIds = new int[taskCounts[rank]];

            MPI.COMM_WORLD.Scatterv(
                    allTaskIds, 0, taskCounts, taskOffsets, MPI.INT,
                    localTaskIds, 0, localTaskIds.length, MPI.INT,
                    0);

            // Each task contributes a pair: task ID and total.
            int[] localResults = new int[localTaskIds.length * 2];
            int[] localCompromised = {0};

            for (int index = 0; index < localTaskIds.length; index++) {
                int taskId = localTaskIds[index];
                int scenario = scenarioForTask(taskId);

                localResults[index * 2] = taskId;
                int compromised = runSimulation(size, steps, scenario);
                localResults[index * 2 + 1] = compromised;
                localCompromised[0] += compromised;
            }

            int[] gatheredResults = new int[taskCount * 2];

            MPI.COMM_WORLD.Gatherv(
                    localResults, 0, localResults.length, MPI.INT,
                    gatheredResults, 0, resultCounts, resultOffsets,
                    MPI.INT, 0);

            int[] batchCompromised = new int[1];
            MPI.COMM_WORLD.Reduce(localCompromised, 0, batchCompromised, 0, 1, MPI.INT, MPI.SUM, 0);

            if (rank == 0) {
                boolean allPassed = true;
                int referenceCompromised = 0;

                System.out.printf(
                        "%n%5s %5s %-12s %8s %8s %9s %7s%n",
                        "Task", "Rank", "Scenario",
                        "Local", "Gathered", "Expected", "Check");

                for (int owner = 0; owner < rankCount; owner++) {
                    for (int index = 0;
                            index < taskCounts[owner];
                            index++) {

                        int taskId = taskOffsets[owner] + index;
                        int offset = taskId * 2;
                        int returnedTaskId = gatheredResults[offset];
                        int gatheredTotal = gatheredResults[offset + 1];

                        int scenario = scenarioForTask(taskId);
                        int localTotal =
                                runSimulation(size, steps, scenario);
                        referenceCompromised += localTotal;
                        int expected =
                                expectedTotal(size, steps, scenario);

                        boolean passed =
                                returnedTaskId == taskId
                                && localTotal == expected
                                && gatheredTotal == localTotal;

                        System.out.printf(
                                "%5d %5d %-12s %8d %8d %9d %7s%n",
                                taskId + 1,
                                owner,
                                scenarioName(scenario),
                                localTotal,
                                gatheredTotal,
                                expected,
                                passed ? "PASS" : "FAIL");

                        if (!passed) {
                            allPassed = false;
                        }
                    }
                }

                if (!allPassed) {
                    throw new AssertionError(
                            "One or more batch results failed verification.");
                }

                if (batchCompromised[0] != referenceCompromised) {
                    throw new AssertionError("Reduced compromised total " + batchCompromised[0]
                            + " differs from the local total " + referenceCompromised + ".");
                }
                System.out.println("Compromised total across all tasks: " + batchCompromised[0]);
                System.out.println(
                        "\nAll " + taskCount + " batch results match local and expected totals.");
                System.out.println(
                        "Collectives: Broadcast, Scatterv, Gatherv, Reduce.");
                System.out.println(
                        "Execution mode: local multicore; no speedup measured.");
            }
        } finally {
            MPI.Finalize();
        }
    }
}
