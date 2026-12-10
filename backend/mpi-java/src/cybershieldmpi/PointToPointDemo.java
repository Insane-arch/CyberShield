package cybershieldmpi;

import cybershield.Network;
import cybershield.NetworkFactory;
import cybershield.ScenarioTask;
import mpi.MPI;
import mpi.Request;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class PointToPointDemo {

    private static final int TASK_TAG = 100;
    private static final int RESULT_TAG = 200;

    private static int runSimulation(int size, int steps, int scenario) {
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

            if (rankCount != 2) {
                if (rank == 0) {
                    System.out.println(
                            "This demonstration requires exactly 2 ranks.");
                    System.out.println("Run with -np 2.");
                }

                return;
            }

            boolean nonBlocking = applicationArgs.length == 1
                    && "--non-blocking".equals(applicationArgs[0]);
            if (applicationArgs.length != 0 && !nonBlocking) {
                if (rank == 0) {
                    System.err.println("Expected no arguments or --non-blocking.");
                }
                return;
            }

            if (rank == 0) {
                System.out.println(
                        "CyberShield - MPJ Point-to-Point Simulation");
                System.out.println("Muhammad Hamza Naseer - 247121");
                System.out.println("Sultan Majeed - 247187");

                // Payload: task ID, computer count, steps, scenario.
                int[] taskData = {
                    1,
                    100,
                    99,
                    NetworkFactory.PROTECTION
                };

                System.out.println("\nCoordinator rank: 0");
                System.out.println("Worker rank: 1");
                System.out.println("Computers: " + taskData[1]);
                System.out.println("Steps: " + taskData[2]);
                System.out.println("Defence: Protect Computer 51");

                // Response: task ID, compromised total.
                int[] resultData = new int[2];
                int localResult;
                int computers = taskData[1];
                int steps = taskData[2];
                int scenario = taskData[3];
                if (nonBlocking) {
                    System.out.println("Communication mode: non-blocking");
                    Request receive = MPI.COMM_WORLD.Irecv(
                            resultData, 0, resultData.length, MPI.INT, 1, RESULT_TAG);
                    Request send = MPI.COMM_WORLD.Isend(
                            taskData, 0, taskData.length, MPI.INT, 1, TASK_TAG);
                    localResult = runSimulation(computers, steps, scenario);
                    Request.Waitall(new Request[] {send, receive});
                } else {
                    MPI.COMM_WORLD.Send(taskData, 0, taskData.length, MPI.INT, 1, TASK_TAG);
                    MPI.COMM_WORLD.Recv(resultData, 0, resultData.length, MPI.INT, 1, RESULT_TAG);
                    localResult = runSimulation(computers, steps, scenario);
                }

                if (resultData[0] != taskData[0]) {
                    throw new IllegalStateException(
                            "Worker returned an unexpected task ID.");
                }

                if (resultData[1] < 0 || resultData[1] > taskData[1]) {
                    throw new IllegalStateException(
                            "Worker returned an invalid compromised total.");
                }


                System.out.println("\nReturned task ID: " + resultData[0]);
                System.out.println("Local total: " + localResult);
                System.out.println("Worker total: " + resultData[1]);

                if (localResult != 50 || resultData[1] != localResult) {
                    throw new AssertionError(
                            "Simulation totals do not match expected result 50.");
                }

                System.out.println(
                        "PASS: Worker result matches local and expected totals.");
            } else {
                int[] taskData = new int[4];

                if (nonBlocking) {
                    MPI.COMM_WORLD.Irecv(taskData, 0, taskData.length, MPI.INT, 0, TASK_TAG).Wait();
                } else {
                    MPI.COMM_WORLD.Recv(taskData, 0, taskData.length, MPI.INT, 0, TASK_TAG);
                }

                int compromisedCount = runSimulation(
                        taskData[1], taskData[2], taskData[3]);

                int[] resultData = {
                    taskData[0],
                    compromisedCount
                };

                if (nonBlocking) {
                    MPI.COMM_WORLD.Isend(resultData, 0, resultData.length, MPI.INT, 0, RESULT_TAG).Wait();
                } else {
                    MPI.COMM_WORLD.Send(resultData, 0, resultData.length, MPI.INT, 0, RESULT_TAG);
                }
            }
        } finally {
            MPI.Finalize();
        }
    }
}
