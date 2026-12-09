package cybershieldmpi;

import java.util.List;
import mpi.MPI;
import mpi.MPIException;
import mpi.Request;

/** Exchanges boundary state between adjacent ranks in the current communicator. */
final class GraphSparseExchange {
    private static final int TAG = 711;
    private final List<GraphCommunicationPlan.Peer> peers;
    private final int[][] sending;
    private final int[][] receiving;
    private final Request[] requests;

    GraphSparseExchange(GraphCommunicationPlan plan, int rank) {
        peers = plan.peers(rank);
        sending = new int[peers.size()][];
        receiving = new int[peers.size()][];
        requests = new Request[peers.size() * 2];
        for (int index = 0; index < peers.size(); index++) {
            sending[index] = new int[peers.get(index).sendVertices().size() + 1];
            receiving[index] = new int[peers.get(index).receiveVertices().size() + 1];
        }
    }

    void blocking(int step, int[] state) throws MPIException {
        // The smallest rank with work left and its first peer choose each other.
        for (int index = 0; index < peers.size(); index++) {
            var peer = peers.get(index);
            pack(step, state, peer.sendVertices(), sending[index]);
            var status = MPI.COMM_WORLD.Sendrecv(sending[index], 0, sending[index].length, MPI.INT, peer.rank(), TAG,
                    receiving[index], 0, receiving[index].length, MPI.INT, peer.rank(), TAG);
            if (status.Get_count(MPI.INT) != receiving[index].length) {
                throw new IllegalStateException("Sparse boundary message length mismatch.");
            }
            apply(step, state, peer.receiveVertices(), receiving[index]);
        }
    }

    void nonblocking(int step, int[] state) throws MPIException {
        int count = peers.size();
        if (count == 0) {
            return;
        }
        for (int index = 0; index < count; index++) {
            var peer = peers.get(index);
            pack(step, state, peer.sendVertices(), sending[index]);
            requests[index] = MPI.COMM_WORLD.Irecv(receiving[index], 0, receiving[index].length,
                    MPI.INT, peer.rank(), TAG);
        }
        for (int index = 0; index < count; index++) {
            requests[count + index] = MPI.COMM_WORLD.Isend(sending[index], 0, sending[index].length,
                    MPI.INT, peers.get(index).rank(), TAG);
        }
        var statuses = Request.Waitall(requests);
        java.lang.ref.Reference.reachabilityFence(sending);
        for (int index = 0; index < count; index++) {
            if (statuses[index].Get_count(MPI.INT) != receiving[index].length) {
                throw new IllegalStateException("Sparse boundary message length mismatch.");
            }
            apply(step, state, peers.get(index).receiveVertices(), receiving[index]);
        }
    }

    private static void pack(int step, int[] state, List<Integer> vertices, int[] packet) {
        packet[0] = step;
        for (int index = 0; index < vertices.size(); index++) {
            packet[index + 1] = state[vertices.get(index)];
        }
    }

    private static void apply(int step, int[] state, List<Integer> vertices, int[] packet) {
        if (packet[0] != step) {
            throw new IllegalStateException("Sparse boundary message step mismatch.");
        }
        for (int index = 0; index < vertices.size(); index++) {
            int value = packet[index + 1];
            if (value != 0 && value != 1) {
                throw new IllegalStateException("Sparse boundary state must be binary.");
            }
            state[vertices.get(index)] = value;
        }
    }
}
