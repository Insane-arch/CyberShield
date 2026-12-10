package cybershieldmpi;

import cybershield.DistributedBatch;
import cybershield.MpjBatchResult;
import cybershield.NetworkFactory;
import java.util.ArrayList;
import java.util.Arrays;
import mpi.MPI;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class BatchSimulation {

    private static int[] readConfiguration(String[] args) {
        if (args.length == 0) {
            return new int[] {1, 100, 99, 12, 0, 0};
        }
        if (args.length < 3 || args.length > 5) {
            throw new IllegalArgumentException("Use no arguments or computers steps tasks [--round-robin] [--structured].");
        }
        boolean roundRobin = false;
        boolean structured = false;
        for (int index = 3; index < args.length; index++) {
            if (!roundRobin && "--round-robin".equals(args[index])) {
                roundRobin = true;
            } else if (!structured && "--structured".equals(args[index])) {
                structured = true;
            } else {
                throw new IllegalArgumentException("Unexpected batch option: " + args[index]);
            }
        }
        int size = Integer.parseInt(args[0]);
        int steps = Integer.parseInt(args[1]);
        int tasks = Integer.parseInt(args[2]);
        if (size < 3 || size > 1000 || steps < 0 || steps > 1000 || tasks < 1 || tasks > 100) {
            throw new IllegalArgumentException("Use 3 to 1000 computers, 0 to 1000 steps, and 1 to 100 tasks.");
        }
        return new int[] {1, size, steps, tasks, roundRobin ? 1 : 0, structured ? 1 : 0};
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

    static int[] orderResults(int[] gathered, int[] assignedIds) {
        if (gathered.length != assignedIds.length * 2) {
            throw new IllegalStateException("Incomplete gathered result buffer.");
        }
        int[] totals = new int[assignedIds.length];
        boolean[] seen = new boolean[assignedIds.length];
        for (int position = 0; position < assignedIds.length; position++) {
            int expectedId = assignedIds[position];
            int returnedId = gathered[position * 2];
            if (returnedId == -1) {
                throw new IllegalStateException("Missing result for task " + (expectedId + 1));
            }
            if (returnedId < 0 || returnedId >= totals.length) {
                throw new IllegalStateException("Out-of-range task ID " + returnedId);
            }
            if (seen[returnedId]) {
                throw new IllegalStateException("Duplicate result for task " + (returnedId + 1));
            }
            if (returnedId != expectedId) {
                throw new IllegalStateException("Unexpected task " + (returnedId + 1)
                        + " in the result slot for task " + (expectedId + 1));
            }
            seen[returnedId] = true;
            totals[returnedId] = gathered[position * 2 + 1];
        }
        return totals;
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

            // Status, computers, steps, task count, round-robin and structured output flags.
            int[] configuration = new int[6];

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
            var tasks = DistributedBatch.chainWorkload(size, steps, taskCount);
            boolean roundRobin = configuration[4] == 1;
            boolean structured = configuration[5] == 1;

            // Store each rank's assigned IDs in a contiguous scatter buffer.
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
            int[] ownersByTask = new int[taskCount];

            if (rank == 0) {
                for (int owner = 0; owner < rankCount; owner++) {
                    for (int index = 0; index < taskCounts[owner]; index++) {
                        int position = taskOffsets[owner] + index;
                        int taskId = roundRobin ? owner + index * rankCount : position;
                        allTaskIds[position] = taskId;
                        ownersByTask[taskId] = owner;
                    }
                }

                System.out.println("\nRanks: " + rankCount);
                System.out.println("Simulation tasks: " + taskCount);
                System.out.println("Computers per task: " + size);
                System.out.println("Steps per task: " + steps);
                System.out.println("Task allocation policy: " + (roundRobin ? "round-robin" : "contiguous"));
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

                localResults[index * 2] = taskId;
                int compromised = tasks.get(taskId).sequentialTotal();
                localResults[index * 2 + 1] = compromised;
                localCompromised[0] += compromised;
            }

            int[] gatheredResults = new int[taskCount * 2];
            Arrays.fill(gatheredResults, -1);

            MPI.COMM_WORLD.Gatherv(
                    localResults, 0, localResults.length, MPI.INT,
                    gatheredResults, 0, resultCounts, resultOffsets,
                    MPI.INT, 0);

            int[] batchCompromised = new int[1];
            MPI.COMM_WORLD.Reduce(localCompromised, 0, batchCompromised, 0, 1, MPI.INT, MPI.SUM, 0);

            if (rank == 0) {
                boolean allPassed = true;
                int referenceCompromised = 0;
                int[] totals = orderResults(gatheredResults, allTaskIds);

                System.out.printf(
                        "%n%5s %5s %-12s %8s %8s %9s %7s%n",
                        "Task", "Rank", "Scenario",
                        "Local", "Gathered", "Expected", "Check");

                for (int taskId = 0; taskId < taskCount; taskId++) {
                    int gatheredTotal = totals[taskId];
                    DistributedBatch.Task task = tasks.get(taskId);
                    int scenario = task.scenario();
                    int localTotal = task.sequentialTotal();
                    referenceCompromised += localTotal;
                    int expected = expectedTotal(size, steps, scenario);
                    boolean passed = localTotal == expected && gatheredTotal == localTotal;

                    System.out.printf(
                            "%5d %5d %-12s %8d %8d %9d %7s%n",
                            taskId + 1,
                            ownersByTask[taskId],
                            scenarioName(scenario),
                            localTotal,
                            gatheredTotal,
                            expected,
                            passed ? "PASS" : "FAIL");

                    if (!passed) {
                        allPassed = false;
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
                if (structured) {
                    var rows = new ArrayList<MpjBatchResult.Task>(taskCount);
                    for (int id = 0; id < taskCount; id++) {
                        rows.add(new MpjBatchResult.Task(id + 1, ownersByTask[id], tasks.get(id).scenario(),
                                totals[id], totals[id]));
                    }
                    new MpjBatchResult(rankCount, size, steps, roundRobin, batchCompromised[0], rows)
                            .toLines().forEach(System.out::println);
                }
                System.out.println("Compromised total across all tasks: " + batchCompromised[0]);
                System.out.println(
                        "\nAll " + taskCount + " batch results match local and expected totals.");
                System.out.println(
                        "Collectives: Broadcast, Scatterv, Gatherv, Reduce.");
                System.out.println(
                        "Execution mode: " + (args.length < 3 ? "unknown" : switch (args[2]) {
                            case "multicore", "smpdev" -> "local multicore";
                            case "niodev" -> "niodev cluster configuration";
                            default -> args[2];
                        }) + "; no speedup measured."
                    );
            }
        } finally {
            MPI.Finalize();
        }
    }
}
