package cybershieldmpi;

import cybershield.Network;
import cybershield.NetworkFactory;
import cybershield.ScenarioTask;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;
import mpi.MPI;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187
//
// Implementation: Sultan Majeed

public class BatchSpeedupBenchmark {
    private static final int TASK_COUNT = 12;
    private static final int COMPUTERS = 500;
    private static final int STEPS = 499;
    private static final int WARMUPS = 3;
    private static final int MEASURED = 6;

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

    private static int expectedTotal(int taskId) {
        switch (scenarioForTask(taskId)) {
            case NetworkFactory.NO_DEFENCE:
                return Math.min(COMPUTERS, STEPS + 1);
            case NetworkFactory.ISOLATION:
                return 1;
            default:
                return Math.min(COMPUTERS / 2, STEPS + 1);
        }
    }

    private static int runTask(int taskId) {
        Network network = NetworkFactory.createChainScenario(
                COMPUTERS, scenarioForTask(taskId));

        ScenarioTask task = new ScenarioTask(network, STEPS);
        task.run();
        return task.getCompromisedCount();
    }

    private static int runTaskSafely(int taskId) {
        try {
            return runTask(taskId);
        } catch (RuntimeException exception) {
            // Preserve participation in collectives after an ordinary
            // simulation failure. Verification will reject this marker.
            return -1;
        }
    }

    private static boolean verifySequential(int[] results) {
        for (int taskId = 0; taskId < TASK_COUNT; taskId++) {
            if (results[taskId] != expectedTotal(taskId)) {
                System.err.println(
                        "Sequential verification failed for task "
                        + (taskId + 1));
                return false;
            }
        }
        return true;
    }

    private static boolean verifyParallel(int[] results) {
        for (int taskId = 0; taskId < TASK_COUNT; taskId++) {
            int offset = taskId * 2;

            if (results[offset] != taskId
                    || results[offset + 1] != expectedTotal(taskId)) {

                System.err.println(
                        "MPJ verification failed for task "
                        + (taskId + 1));
                return false;
            }
        }
        return true;
    }

    private static double average(double[] values) {
        double total = 0;
        for (double value : values) {
            total += value;
        }
        return total / values.length;
    }

    private static void printSummary(
            int ranks, double[] sequential, double[] parallel) {

        double sequentialAverage = average(sequential);
        double parallelAverage = average(parallel);
        double speedup = sequentialAverage / parallelAverage;
        double efficiency = speedup / ranks * 100.0;

        System.out.println(
                "\nAll 12 task totals passed verification "
                + "in every warm-up and measured mode.");

        System.out.printf(
                Locale.ROOT,
                "Average sequential batch time: %.3f ms%n",
                sequentialAverage);

        System.out.printf(
                Locale.ROOT,
                "Average MPJ batch time:        %.3f ms%n",
                parallelAverage);

        System.out.printf(
                Locale.ROOT, "Speedup: %.2fx%n", speedup);

        System.out.printf(
                Locale.ROOT, "Efficiency: %.2f%%%n", efficiency);

        System.out.println(
                "\nBoth timings include fresh network construction, "
                + "simulation and result collection.");
        System.out.println(
                "MPJ timing also includes Scatterv, Gatherv "
                + "and completion synchronization.");
        System.out.println(
                "Initial synchronization, buffer preparation, "
                + "verification and printing are excluded.");
        System.out.println(
                "JVM startup, MPI initialization and CSV export are excluded.");
        System.out.println(
                "Rank 0 participates in the parallel simulation.");
        System.out.println(
                "Baseline runs inside MPJ while other ranks wait; "
                + "runtime activity may affect timing.");
        System.out.println(
                "Execution mode: local multicore, not multiple computers.");
        System.out.println(
                "Efficiency is speedup divided by ranks, "
                + "not CPU utilization.");
    }

    private static void exportMeasurements(
            int ranks,
            double[] sequential,
            double[] parallel,
            boolean[] mpjFirst) {

        String filename = "mpj-batch-ranks-" + ranks
                + "-" + UUID.randomUUID() + ".csv";

        Path destination = Paths.get("out", "benchmarks", filename);

        try {
            Path saved = BatchBenchmarkCsvExporter.export(
                    destination,
                    ranks,
                    TASK_COUNT,
                    COMPUTERS,
                    STEPS,
                    WARMUPS,
                    sequential,
                    parallel,
                    mpjFirst);

            System.out.println("\nCSV EXPORT PASS");
            System.out.println("CSV file: " + saved);
            System.out.println("Measurement rows: " + sequential.length);
            System.out.println(
                    "CSV ratios are per run; the console summary "
                    + "uses the ratio of average times.");
        } catch (IOException | IllegalArgumentException
                | SecurityException exception) {

            System.err.println("\nCSV EXPORT FAILED: "
                    + exception.getMessage());
            System.err.println(
                    "Benchmark results above remain available, "
                    + "but a complete CSV was not confirmed.");
        }
    }

    public static void main(String[] args) throws Exception {
        String[] applicationArgs = MPI.Init(args);

        try {
            int rank = MPI.COMM_WORLD.Rank();
            int ranks = MPI.COMM_WORLD.Size();

            int[] configurationValid = new int[1];

            if (rank == 0) {
                configurationValid[0] =
                        ranks >= 1 && ranks <= TASK_COUNT
                        && applicationArgs.length == 0 ? 1 : 0;

                if (configurationValid[0] == 0) {
                    System.err.println(
                            "Use 1 to 12 ranks and no application arguments.");
                }
            }

            MPI.COMM_WORLD.Bcast(
                    configurationValid, 0, 1, MPI.INT, 0);

            if (configurationValid[0] == 0) {
                return;
            }

            int[] taskCounts = new int[ranks];
            int[] taskOffsets = new int[ranks];
            int[] resultCounts = new int[ranks];
            int[] resultOffsets = new int[ranks];

            int offset = 0;

            for (int owner = 0; owner < ranks; owner++) {
                taskCounts[owner] = TASK_COUNT / ranks
                        + (owner < TASK_COUNT % ranks ? 1 : 0);

                taskOffsets[owner] = offset;
                resultCounts[owner] = taskCounts[owner] * 2;
                resultOffsets[owner] = offset * 2;
                offset += taskCounts[owner];
            }

            int[] taskIds = new int[TASK_COUNT];

            if (rank == 0) {
                for (int taskId = 0; taskId < TASK_COUNT; taskId++) {
                    taskIds[taskId] = taskId;
                }

                System.out.println("CyberShield - MPJ Batch Speedup Benchmark");
                System.out.println("Muhammad Hamza Naseer - 247121");
                System.out.println("Sultan Majeed - 247187");
                System.out.println("\nRanks: " + ranks);
                System.out.println("Tasks: " + TASK_COUNT);
                System.out.println("Computers per task: " + COMPUTERS);
                System.out.println("Steps per task: " + STEPS);
                System.out.println("Warm-up pairs: " + WARMUPS);
                System.out.println("Measured pairs: " + MEASURED);
                System.out.println("Java version: "
                        + System.getProperty("java.version"));
                System.out.println("Available JVM processors: "
                        + Runtime.getRuntime().availableProcessors());

                System.out.println("\nTask allocation:");
                for (int owner = 0; owner < ranks; owner++) {
                    System.out.println(
                            "Rank " + owner + ": "
                            + taskCounts[owner] + " tasks");
                }

                System.out.println("\nWarming up both modes...");
            }

            double[] sequentialTimes = new double[MEASURED];
            double[] parallelTimes = new double[MEASURED];
            boolean[] recordedOrder = new boolean[MEASURED];

            for (int round = 0; round < WARMUPS + MEASURED; round++) {
                boolean measured = round >= WARMUPS;
                int measuredIndex = round - WARMUPS;

                boolean parallelFirst = measured
                        ? measuredIndex % 2 == 0
                        : round % 2 == 0;

                double sequentialMillis = 0;
                double parallelMillis = 0;

                if (rank == 0 && round == WARMUPS) {
                    System.out.printf(
                            Locale.ROOT,
                            "%n%5s %-12s %16s %16s%n",
                            "Run", "First mode", "Sequential ms", "MPJ ms");
                }

                for (int position = 0; position < 2; position++) {
                    boolean parallelMode =
                            position == 0 ? parallelFirst : !parallelFirst;

                    int[] sequentialResults = new int[TASK_COUNT];
                    int[] localTaskIds = new int[taskCounts[rank]];
                    int[] localResults = new int[taskCounts[rank] * 2];
                    int[] gatheredResults = new int[TASK_COUNT * 2];

                    MPI.COMM_WORLD.Barrier();

                    long start = rank == 0 ? System.nanoTime() : 0;

                    if (parallelMode) {
                        MPI.COMM_WORLD.Scatterv(
                                taskIds, 0, taskCounts, taskOffsets, MPI.INT,
                                localTaskIds, 0, localTaskIds.length,
                                MPI.INT, 0);

                        for (int index = 0;
                                index < localTaskIds.length; index++) {

                            int taskId = localTaskIds[index];
                            localResults[index * 2] = taskId;
                            localResults[index * 2 + 1] =
                                    runTaskSafely(taskId);
                        }

                        MPI.COMM_WORLD.Gatherv(
                                localResults, 0, localResults.length, MPI.INT,
                                gatheredResults, 0,
                                resultCounts, resultOffsets, MPI.INT, 0);

                        MPI.COMM_WORLD.Barrier();

                        if (rank == 0) {
                            parallelMillis =
                                    (System.nanoTime() - start) / 1_000_000.0;
                        }
                    } else {
                        if (rank == 0) {
                            for (int taskId = 0;
                                    taskId < TASK_COUNT; taskId++) {

                                sequentialResults[taskId] =
                                        runTaskSafely(taskId);
                            }

                            sequentialMillis =
                                    (System.nanoTime() - start) / 1_000_000.0;
                        }

                        // Outside sequential timing.
                        MPI.COMM_WORLD.Barrier();
                    }

                    int[] passed = new int[1];

                    if (rank == 0) {
                        boolean valid = parallelMode
                                ? verifyParallel(gatheredResults)
                                : verifySequential(sequentialResults);

                        passed[0] = valid ? 1 : 0;
                    }

                    MPI.COMM_WORLD.Bcast(passed, 0, 1, MPI.INT, 0);

                    if (passed[0] == 0) {
                        if (rank == 0) {
                            System.err.println(
                                    "BENCHMARK FAILED: no performance "
                                    + "summary or CSV will be produced.");
                        }
                        return;
                    }
                }

                if (rank == 0 && measured) {
                    sequentialTimes[measuredIndex] = sequentialMillis;
                    parallelTimes[measuredIndex] = parallelMillis;
                    recordedOrder[measuredIndex] = parallelFirst;

                    System.out.printf(
                            Locale.ROOT,
                            "%5d %-12s %16.3f %16.3f%n",
                            measuredIndex + 1,
                            parallelFirst ? "MPJ" : "Sequential",
                            sequentialMillis,
                            parallelMillis);
                }
            }

            if (rank == 0) {
                printSummary(ranks, sequentialTimes, parallelTimes);

                // Export only after every measurement has passed verification.
                exportMeasurements(
                        ranks, sequentialTimes, parallelTimes, recordedOrder);
            }
        } finally {
            MPI.Finalize();
        }
    }
}