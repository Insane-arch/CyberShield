package cybershieldmpi;

import java.util.List;
import mpi.MPI;
import mpi.Request;

final class BoundaryExchange {
    enum Strategy { COLLECTIVE, BLOCKING, NONBLOCKING }

    private static final int BOUNDARY_TAG = 710;
    private final Strategy strategy;
    private final List<ChainPartition.Boundary> edges;
    private final int[] publication = new int[3];
    private final int[] gathered;
    private final int[][] sending;
    private final int[][] receiving;
    private final Request[] requests;

    BoundaryExchange(Strategy strategy, ChainPartition.Partition partition, int ranks) {
        this.strategy = strategy;
        edges = partition.boundaries();
        gathered = strategy == Strategy.COLLECTIVE ? new int[ranks * 3] : new int[0];
        sending = new int[edges.size()][2];
        receiving = new int[edges.size()][2];
        requests = new Request[edges.size() * 2];
    }

    boolean step(int step, PartitionState state) throws Exception {
        state.boundaryState(publication, 1);
        publication[0] = step;
        switch (strategy) {
            case COLLECTIVE -> {
                MPI.COMM_WORLD.Allgather(publication, 0, 3, MPI.INT, gathered, 0, 3, MPI.INT);
                for (int index = 0; index < edges.size(); index++) {
                    var edge = edges.get(index);
                    int offset = edge.remoteRank() * 3;
                    receiving[index][0] = gathered[offset];
                    receiving[index][1] = gathered[offset + (isLeft(edge) ? 2 : 1)];
                }
                state.prepareInterior();
            }
            case BLOCKING -> {
                for (int index = 0; index < edges.size(); index++) {
                    fillMessage(index, step);
                    int peer = edges.get(index).remoteRank();
                    MPI.COMM_WORLD.Sendrecv(sending[index], 0, 2, MPI.INT, peer, BOUNDARY_TAG,
                            receiving[index], 0, 2, MPI.INT, peer, BOUNDARY_TAG);
                }
                state.prepareInterior();
            }
            case NONBLOCKING -> {
                for (int index = 0; index < edges.size(); index++) {
                    int peer = edges.get(index).remoteRank();
                    requests[index] = MPI.COMM_WORLD.Irecv(receiving[index], 0, 2, MPI.INT, peer, BOUNDARY_TAG);
                }
                for (int index = 0; index < edges.size(); index++) {
                    fillMessage(index, step);
                    int peer = edges.get(index).remoteRank();
                    requests[edges.size() + index] = MPI.COMM_WORLD.Isend(sending[index], 0, 2, MPI.INT, peer,
                            BOUNDARY_TAG);
                }
                state.prepareInterior();
                if (requests.length > 0) {
                    Request.Waitall(requests);
                }
            }
        }
        int left = 0;
        int right = 0;
        for (int index = 0; index < edges.size(); index++) {
            int flag = receiving[index][1];
            if (receiving[index][0] != step || (flag != 0 && flag != 1)) {
                throw new IllegalStateException("Invalid boundary state for graph step " + step);
            }
            if (isLeft(edges.get(index))) {
                left = flag;
            } else {
                right = flag;
            }
        }
        return state.finishStep(left, right);
    }

    private void fillMessage(int index, int step) {
        sending[index][0] = step;
        sending[index][1] = publication[isLeft(edges.get(index)) ? 1 : 2];
    }

    private static boolean isLeft(ChainPartition.Boundary edge) {
        return edge.remoteComputer() < edge.localComputer();
    }
}
