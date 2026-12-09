package cybershieldmpi;

import cybershield.GraphCheckpoint;
import java.nio.file.Path;
import mpi.MPI;

/** MPJ launcher fixture that verifies restored state before executing the next step. */
public final class GraphCheckpointRestoreChecks {
    public static void main(String[] arguments) throws Exception {
        String[] args = MPI.Init(arguments);
        try {
            int rank = MPI.COMM_WORLD.Rank();
            int ranks = MPI.COMM_WORLD.Size();
            var workload = new GraphCheckpoint.Workload(11, 8, 0);
            var graph = new ChainPartition(workload.computers(), ranks);
            var collection = new GraphStateCollection(graph, workload.computers(), ranks);
            var state = new PartitionState(graph.partition(rank), workload.computers(), workload.scenario());
            var restoration = collection.restore(rank, Path.of(args[0]), workload, state);
            int[] snapshot = collection.collect(state.snapshot());
            if (rank == 0) {
                var reference = new SequentialStepReference(workload.computers(), workload.scenario());
                reference.advanceTo(4);
                if (restoration.completedSteps() != 4 || restoration.converged() || reference.firstMismatch(snapshot) != 0) {
                    throw new AssertionError("Restored partition state disagrees with the step 4 reference.");
                }
                System.out.println("PASS: Fresh MPJ process restored and repartitioned verified graph state at step 4.");
            }
        } finally {
            MPI.Finalize();
        }
    }
}
