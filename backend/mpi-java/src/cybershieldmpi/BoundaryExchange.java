package cybershieldmpi;

import cybershield.MpjGraphResult.Exchange;
import java.util.List;
import mpi.MPI;
import mpi.Request;

final class BoundaryExchange {
    private static final int BOUNDARY_TAG = 710;
    private final Exchange strategy;
    private final boolean waitBeforeCompute;
    private final List<ChainPartition.Boundary> edges;
    private final int[] publication = new int[3];
    private final int[] gathered;
    private final int[][] sending;
    private final int[][] receiving;
    private final Request[] requests;
    private long computationNanos;
    private long exchangeNanos;
    private long postingNanos;
    private long waitingNanos;
    private int allgathers;
    private int sendReceives;
    private int receivesPosted;
    private int sendsPosted;
    private int waits;

    BoundaryExchange(Exchange strategy, ChainPartition.Partition partition, int ranks) {
        this(strategy, partition, ranks, false);
    }

    BoundaryExchange(Exchange strategy, ChainPartition.Partition partition, int ranks, boolean waitBeforeCompute) {
        this.strategy = strategy;
        this.waitBeforeCompute = waitBeforeCompute;
        edges = partition.boundaries();
        gathered = strategy == Exchange.COLLECTIVE ? new int[ranks * 3] : new int[0];
        sending = new int[edges.size()][2];
        receiving = new int[edges.size()][2];
        requests = new Request[edges.size() * 2];
    }

    boolean step(int step, PartitionState state) throws Exception {
        state.boundaryState(publication, 1);
        publication[0] = step;
        long started = System.nanoTime();
        switch (strategy) {
            case COLLECTIVE -> {
                MPI.COMM_WORLD.Allgather(publication, 0, 3, MPI.INT, gathered, 0, 3, MPI.INT);
                allgathers++;
                exchangeNanos += System.nanoTime() - started;
                for (int index = 0; index < edges.size(); index++) {
                    var edge = edges.get(index);
                    int offset = edge.remoteRank() * 3;
                    receiving[index][0] = gathered[offset];
                    receiving[index][1] = gathered[offset + (isLeft(edge) ? 2 : 1)];
                }
                prepareInterior(state);
            }
            case BLOCKING -> {
                for (int index = 0; index < edges.size(); index++) {
                    fillMessage(index, step);
                    int peer = edges.get(index).remoteRank();
                    MPI.COMM_WORLD.Sendrecv(sending[index], 0, 2, MPI.INT, peer, BOUNDARY_TAG,
                            receiving[index], 0, 2, MPI.INT, peer, BOUNDARY_TAG);
                    sendReceives++;
                }
                if (!edges.isEmpty()) {
                    exchangeNanos += System.nanoTime() - started;
                }
                prepareInterior(state);
            }
            case NONBLOCKING -> {
                for (int index = 0; index < edges.size(); index++) {
                    int peer = edges.get(index).remoteRank();
                    requests[index] = MPI.COMM_WORLD.Irecv(receiving[index], 0, 2, MPI.INT, peer, BOUNDARY_TAG);
                    receivesPosted++;
                }
                for (int index = 0; index < edges.size(); index++) {
                    fillMessage(index, step);
                    int peer = edges.get(index).remoteRank();
                    requests[edges.size() + index] = MPI.COMM_WORLD.Isend(sending[index], 0, 2, MPI.INT, peer,
                            BOUNDARY_TAG);
                    sendsPosted++;
                }
                if (requests.length > 0) {
                    long elapsed = System.nanoTime() - started;
                    postingNanos += elapsed;
                    exchangeNanos += elapsed;
                }
                if (!waitBeforeCompute) {
                    prepareInterior(state);
                }
                if (requests.length > 0) {
                    started = System.nanoTime();
                    Request.Waitall(requests);
                    waits++;
                    long elapsed = System.nanoTime() - started;
                    waitingNanos += elapsed;
                    exchangeNanos += elapsed;
                }
                if (waitBeforeCompute) {
                    prepareInterior(state);
                }
            }
        }
        int left = 0;
        int right = 0;
        for (int index = 0; index < edges.size(); index++) {
            int flag = validateBoundaryState(step, receiving[index][0], receiving[index][1]);
            if (isLeft(edges.get(index))) {
                left = flag;
            } else {
                right = flag;
            }
        }
        started = System.nanoTime();
        boolean changed = state.finishStep(left, right);
        computationNanos += System.nanoTime() - started;
        return changed;
    }

    static int validateBoundaryState(int step, int receivedStep, int active) {
        if (receivedStep != step) {
            throw new IllegalStateException("Invalid boundary step: expected " + step + ", received " + receivedStep + ".");
        }
        if (active != 0 && active != 1) {
            throw new IllegalStateException("Invalid boundary state at step " + step + ": " + active + ".");
        }
        return active;
    }

    private void prepareInterior(PartitionState state) {
        long started = System.nanoTime();
        state.prepareInterior();
        computationNanos += System.nanoTime() - started;
    }

    long computationNanos() {
        return computationNanos;
    }

    long exchangeNanos() {
        return exchangeNanos;
    }

    long postingNanos() {
        return postingNanos;
    }

    long waitingNanos() {
        return waitingNanos;
    }

    void recordOperations(long[] metrics, int offset) {
        metrics[offset] = allgathers;
        metrics[offset + 1] = sendReceives;
        metrics[offset + 2] = receivesPosted;
        metrics[offset + 3] = sendsPosted;
        metrics[offset + 4] = waits;
    }

    private void fillMessage(int index, int step) {
        sending[index][0] = step;
        sending[index][1] = publication[isLeft(edges.get(index)) ? 1 : 2];
    }

    private static boolean isLeft(ChainPartition.Boundary edge) {
        return edge.remoteComputer() < edge.localComputer();
    }
}
