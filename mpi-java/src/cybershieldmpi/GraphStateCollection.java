package cybershieldmpi;

import mpi.MPI;

/** Assembles one completed graph state in global computer order on rank zero. */
final class GraphStateCollection {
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

    int partitionSize(int rank) {
        return counts[rank];
    }

    int[] partitionSizes() {
        return counts.clone();
    }
}
