package cybershieldmpi;

import cybershield.Network;
import cybershield.NetworkFactory;
import cybershield.ScenarioTask;
import mpi.MPI;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class CollectiveSimulation {

    private static int runSimulation(
            int size, int steps, int scenario) {

        Network network =
                NetworkFactory.createChainScenario(size, scenario);

        ScenarioTask task = new ScenarioTask(network, steps);
        task.run();

        return task.getCompromisedCount();
    }

    private static void printUsage() {
        System.out.println(
                "Usage: CollectiveSimulation [computers] [steps]");
        System.out.println(
                "Computers: 3 to 1000; steps: 0 to 1000.");
        System.out.println("Defaults: 100 computers, 99 steps.");
        System.out.println("Run with exactly 3 MPJ ranks.");
    }

    private static void configure(
            String[] applicationArgs, int[] configuration) {

        // Status: 1 = run, 0 = help, -1 = invalid arguments.
        configuration[0] = 1;
        configuration[1] = 100;
        configuration[2] = 99;

        if (applicationArgs.length == 1
                && "--help".equals(applicationArgs[0])) {
            configuration[0] = 0;
            printUsage();
            return;
        }

        if (applicationArgs.length != 0
                && applicationArgs.length != 2) {
            configuration[0] = -1;
            System.out.println(
                    "Supply both computer count and step count, or neither.");
            printUsage();
            return;
        }

        if (applicationArgs.length == 2) {
            try {
                configuration[1] =
                        Integer.parseInt(applicationArgs[0]);
                configuration[2] =
                        Integer.parseInt(applicationArgs[1]);
            } catch (NumberFormatException exception) {
                configuration[0] = -1;
                System.out.println(
                        "Computer count and step count must be integers.");
                printUsage();
                return;
            }
        }

        if (configuration[1] < 3 || configuration[1] > 1000
                || configuration[2] < 0 || configuration[2] > 1000) {
            configuration[0] = -1;
            System.out.println("Configuration is outside the allowed range.");
            printUsage();
        }
    }

    public static void main(String[] args) throws Exception {
        // MPJ returns application arguments after consuming launcher arguments.
        String[] applicationArgs = MPI.Init(args);

        try {
            int rank = MPI.COMM_WORLD.Rank();
            int rankCount = MPI.COMM_WORLD.Size();

            if (rankCount != 3) {
                if (rank == 0) {
                    System.out.println(
                            "This demonstration requires exactly 3 ranks.");
                    System.out.println("Run with -np 3.");
                }
                return;
            }

            // Status, computer count, step count.
            int[] configuration = new int[3];

            if (rank == 0) {
                System.out.println(
                        "CyberShield - Configurable MPJ Collectives");
                System.out.println("Muhammad Hamza Naseer - 247121");
                System.out.println("Sultan Majeed - 247187");
                System.out.println();

                configure(applicationArgs, configuration);
            }

            // Every rank receives the decision, including invalid-input cases.
            MPI.COMM_WORLD.Bcast(
                    configuration, 0, configuration.length,
                    MPI.INT, 0);

            if (configuration[0] != 1) {
                if (rank == 0 && configuration[0] == -1) {
                    System.out.println(
                            "No simulation tasks were executed.");
                }
                return;
            }

            int size = configuration[1];
            int steps = configuration[2];
            int protectedId = size / 2 + 1;

            int[] scenarioAssignments = new int[3];

            if (rank == 0) {
                scenarioAssignments[0] = NetworkFactory.NO_DEFENCE;
                scenarioAssignments[1] = NetworkFactory.ISOLATION;
                scenarioAssignments[2] = NetworkFactory.PROTECTION;
            }

            int[] assignedScenario = new int[1];

            MPI.COMM_WORLD.Scatter(
                    scenarioAssignments, 0, 1, MPI.INT,
                    assignedScenario, 0, 1, MPI.INT,
                    0);

            int total = runSimulation(
                    size, steps, assignedScenario[0]);

            int[] localResult = {
                assignedScenario[0],
                total
            };

            int[] gatheredResults = new int[rankCount * 2];

            MPI.COMM_WORLD.Gather(
                    localResult, 0, localResult.length, MPI.INT,
                    gatheredResults, 0, localResult.length, MPI.INT,
                    0);

            if (rank == 0) {
                String[] names = {
                    "No defence",
                    "Isolate Computer 1",
                    "Protect Computer " + protectedId
                };

                // Computer 1 starts compromised, even with zero steps.
                int[] expectedTotals = {
                    Math.min(size, steps + 1),
                    1,
                    Math.min(protectedId - 1, steps + 1)
                };

                System.out.println("Ranks: " + rankCount);
                System.out.println("Computers per task: " + size);
                System.out.println("Steps per task: " + steps);
                System.out.println("Protection target: Computer " + protectedId);
                System.out.println(
                        "Collectives: Broadcast, Scatter, Gather");

                System.out.printf(
                        "%n%6s %-22s %8s %8s %9s %7s%n",
                        "Rank", "Scenario", "Local",
                        "Gathered", "Expected", "Check");

                boolean allPassed = true;

                for (int sourceRank = 0;
                        sourceRank < rankCount;
                        sourceRank++) {

                    int offset = sourceRank * 2;
                    int returnedScenario = gatheredResults[offset];
                    int gatheredTotal = gatheredResults[offset + 1];

                    int referenceTotal = runSimulation(
                            size, steps, scenarioAssignments[sourceRank]);

                    boolean passed =
                            returnedScenario == scenarioAssignments[sourceRank]
                            && referenceTotal == expectedTotals[sourceRank]
                            && gatheredTotal == referenceTotal;

                    System.out.printf(
                            "%6d %-22s %8d %8d %9d %7s%n",
                            sourceRank,
                            names[sourceRank],
                            referenceTotal,
                            gatheredTotal,
                            expectedTotals[sourceRank],
                            passed ? "PASS" : "FAIL");

                    if (!passed) {
                        allPassed = false;
                    }
                }

                if (!allPassed) {
                    throw new AssertionError(
                            "One or more collective results failed verification.");
                }

                System.out.println(
                        "\nAll 3 gathered results match local and expected totals.");
                System.out.println(
                        "Rank 0 participates in simulation and result collection.");
                System.out.println(
                        "Execution mode: local multicore; no speedup measured.");
            }
        } finally {
            MPI.Finalize();
        }
    }
}