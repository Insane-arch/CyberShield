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

    public static void main(String[] args) throws Exception {
        MPI.Init(args);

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

            // Each rank has its own buffers.
            int[] configuration = new int[2];
            int[] scenarioAssignments = new int[3];

            if (rank == 0) {
                System.out.println(
                        "CyberShield - MPJ Collective Simulation");
                System.out.println("Muhammad Hamza Naseer - 247121");
                System.out.println("Sultan Majeed - 247187");

                configuration[0] = 100;
                configuration[1] = 99;

                scenarioAssignments[0] = NetworkFactory.NO_DEFENCE;
                scenarioAssignments[1] = NetworkFactory.ISOLATION;
                scenarioAssignments[2] = NetworkFactory.PROTECTION;
            }

            // Every rank receives the same two configuration integers.
            MPI.COMM_WORLD.Bcast(
                    configuration, 0, configuration.length,
                    MPI.INT, 0);

            int[] assignedScenario = new int[1];

            // Each rank receives one scenario identifier.
            MPI.COMM_WORLD.Scatter(
                    scenarioAssignments, 0, 1, MPI.INT,
                    assignedScenario, 0, 1, MPI.INT,
                    0);

            int size = configuration[0];
            int steps = configuration[1];

            int total = runSimulation(
                    size, steps, assignedScenario[0]);

            // Each rank contributes its scenario ID and result.
            int[] localResult = {
                assignedScenario[0],
                total
            };

            int[] gatheredResults = new int[rankCount * 2];

            MPI.COMM_WORLD.Gather(
                    localResult, 0, localResult.length, MPI.INT,
                    gatheredResults, 0, localResult.length, MPI.INT,
                    0);

            // All communication is complete before root verifies results.
            if (rank == 0) {
                String[] names = {
                    "No defence",
                    "Isolate Computer 1",
                    "Protect Computer 51"
                };

                int[] expectedTotals = {100, 1, 50};

                System.out.println("\nRanks: " + rankCount);
                System.out.println("Computers per task: " + size);
                System.out.println("Steps per task: " + steps);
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
                            size,
                            steps,
                            scenarioAssignments[sourceRank]);

                    boolean passed =
                            returnedScenario
                                    == scenarioAssignments[sourceRank]
                            && referenceTotal
                                    == expectedTotals[sourceRank]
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