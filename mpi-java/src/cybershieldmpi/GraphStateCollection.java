package cybershieldmpi;

import cybershield.GraphCheckpoint;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import mpi.MPI;

/** Assembles one completed graph state in global computer order on rank zero. */
final class GraphStateCollection {
    record Restoration(int completedSteps, boolean converged) {
    }

    private final int[] counts;
    private final int[] offsets;
    private final int[] global;

    GraphStateCollection(ChainPartition graph, int computers, int ranks) {
        counts = new int[ranks];
        offsets = new int[ranks];
        for (int rank = 0; rank < ranks; rank++) {
            var block = graph.partition(rank);
            counts[rank] = block.size();
            offsets[rank] = block.firstComputer() - 1;
        }
        global = new int[computers];
    }

    /** Until the next collection, rank zero can read the assembled snapshot. */
    int[] collect(int[] local) throws Exception {
        MPI.COMM_WORLD.Gatherv(local, 0, local.length, MPI.INT, global, 0, counts, offsets, MPI.INT, 0);
        return global;
    }

    /** Every rank captures the same completed step; rank zero owns the portable snapshot. */
    GraphCheckpoint.Snapshot checkpoint(int[] local, int rank, GraphCheckpoint.Workload workload,
            int completedSteps, boolean converged) throws Exception {
        int[] gathered = collect(local);
        return rank == 0
                ? new GraphCheckpoint.Snapshot(workload, completedSteps, converged,
                        Arrays.stream(gathered).boxed().toList())
                : null;
    }

    Restoration restore(int rank, Path file, GraphCheckpoint.Workload workload, PartitionState local)
            throws Exception {
        int[] status = new int[3];
        if (rank == 0) {
            try {
                var snapshot = GraphCheckpoint.read(file, workload);
                for (int index = 0; index < global.length; index++) {
                    global[index] = snapshot.state().get(index);
                }
                status[0] = 1;
                status[1] = snapshot.completedSteps();
                status[2] = snapshot.converged() ? 1 : 0;
            } catch (IOException failure) {
                System.err.println("Graph checkpoint restore failed: " + failure.getMessage());
            }
        }
        MPI.COMM_WORLD.Bcast(status, 0, status.length, MPI.INT, 0);
        if (status[0] == 0) {
            throw new IOException("Graph checkpoint restore was rejected.");
        }
        MPI.COMM_WORLD.Bcast(global, 0, global.length, MPI.INT, 0);
        local.restore(global);
        return new Restoration(status[1], status[2] == 1);
    }

    int partitionSize(int rank) {
        return counts[rank];
    }

    int[] partitionSizes() {
        return counts.clone();
    }
}
