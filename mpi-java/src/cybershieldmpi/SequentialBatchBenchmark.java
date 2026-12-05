package cybershieldmpi;

import cybershield.Network;
import cybershield.NetworkFactory;
import cybershield.ScenarioTask;
import java.util.Locale;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187
//
// Implementation: Sultan Majeed

public class SequentialBatchBenchmark {
    private static final int TASK_COUNT = 12;
    private static final int COMPUTERS = 500;
    private static final int STEPS = 499;
    private static final int WARMUP_RUNS = 3;
    private static final int MEASURED_RUNS = 6;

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

    private static int expectedTotal(int scenario) {
        switch (scenario) {
            case NetworkFactory.NO_DEFENCE:
                return Math.min(COMPUTERS, STEPS + 1);
            case NetworkFactory.ISOLATION:
                return 1;
            case NetworkFactory.PROTECTION:
                return Math.min(COMPUTERS / 2, STEPS + 1);
            default:
                throw new IllegalArgumentException("Unknown scenario.");
        }
    }

    private static int[] runBatch() {
        int[] results = new int[TASK_COUNT];

        for (int taskId = 0; taskId < TASK_COUNT; taskId++) {
            int scenario = scenarioForTask(taskId);

            // Every task and every run receives a fresh network.
            Network network = NetworkFactory.createChainScenario(
                    COMPUTERS, scenario);

            ScenarioTask task = new ScenarioTask(network, STEPS);
            task.run();

            results[taskId] = task.getCompromisedCount();
        }

        return results;
    }

    private static void verify(int[] results) {
        if (results.length != TASK_COUNT) {
            throw new AssertionError("Incorrect result count.");
        }

        for (int taskId = 0; taskId < TASK_COUNT; taskId++) {
            int expected = expectedTotal(scenarioForTask(taskId));

            if (results[taskId] != expected) {
                throw new AssertionError(
                        "Task " + (taskId + 1)
                        + ": expected " + expected
                        + ", received " + results[taskId]);
            }
        }
    }

    public static void main(String[] args) {
        if (args.length != 0) {
            System.err.println(
                    "Usage: java -cp \"out\\mpi;out\" "
                    + "cybershieldmpi.SequentialBatchBenchmark");
            System.exit(2);
            return;
        }

        System.out.println("CyberShield - Sequential Batch Benchmark");
        System.out.println("Muhammad Hamza Naseer - 247121");
        System.out.println("Sultan Majeed - 247187");

        System.out.println("\nSimulation tasks: " + TASK_COUNT);
        System.out.println("Computers per task: " + COMPUTERS);
        System.out.println("Steps per task: " + STEPS);
        System.out.println("Execution: one thread, tasks run consecutively");
        System.out.println("Warm-up runs: " + WARMUP_RUNS);
        System.out.println("Measured runs: " + MEASURED_RUNS);
        System.out.println("Java version: "
                + System.getProperty("java.version"));
        System.out.println("Available JVM processors: "
                + Runtime.getRuntime().availableProcessors());

        System.out.println("\nWarming up...");

        for (int run = 0; run < WARMUP_RUNS; run++) {
            verify(runBatch());
        }

        double totalMillis = 0;
        double minimumMillis = Double.POSITIVE_INFINITY;
        double maximumMillis = 0;

        System.out.printf(
                Locale.ROOT, "%n%5s %18s%n", "Run", "Sequential ms");

        for (int run = 1; run <= MEASURED_RUNS; run++) {
            long start = System.nanoTime();

            int[] results = runBatch();

            long elapsed = System.nanoTime() - start;

            // Verification and printing are outside the measured interval.
            verify(results);

            double millis = elapsed / 1_000_000.0;
            totalMillis += millis;
            minimumMillis = Math.min(minimumMillis, millis);
            maximumMillis = Math.max(maximumMillis, millis);

            System.out.printf(
                    Locale.ROOT, "%5d %18.3f%n", run, millis);
        }

        System.out.println(
                "\nAll 12 task totals matched expected values "
                + "in every warm-up and measured run.");

        System.out.printf(
                Locale.ROOT,
                "Average sequential batch time: %.3f ms%n",
                totalMillis / MEASURED_RUNS);

        System.out.printf(
                Locale.ROOT,
                "Minimum sequential batch time: %.3f ms%n",
                minimumMillis);

        System.out.printf(
                Locale.ROOT,
                "Maximum sequential batch time: %.3f ms%n",
                maximumMillis);

        System.out.println(
                "\nTiming includes fresh network construction, "
                + "task execution and result collection.");
        System.out.println(
                "Verification, printing and JVM startup are excluded.");
        System.out.println(
                "No MPJ speedup is calculated by this program.");
    }
}