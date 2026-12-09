package cybershieldmpi;

import java.util.List;
import mpi.MPI;
import mpi.MPIException;
import mpi.Request;

/** Exchanges boundary state between adjacent ranks in the current communicator. */
final class GraphSparseExchange {
    private static final int TAG = 711;
    private final List<GraphCommunicationPlan.Peer> peers;

    GraphSparseExchange(GraphCommunicationPlan plan, int rank) {
        peers = plan.peers(rank);
    }

    void blocking(int step, int[] state) throws MPIException {
        // The smallest rank with work left and its first peer choose each other.
        for (var peer : peers) {
            int[] sending = packet(step, state, peer.sendVertices());
            int[] receiving = new int[peer.receiveVertices().size() + 1];
            var status = MPI.COMM_WORLD.Sendrecv(sending, 0, sending.length, MPI.INT, peer.rank(), TAG,
                    receiving, 0, receiving.length, MPI.INT, peer.rank(), TAG);
            if (status.Get_count(MPI.INT) != receiving.length) {
                throw new IllegalStateException("Sparse boundary message length mismatch.");
            }
            apply(step, state, peer.receiveVertices(), receiving);
        }
    }

    void nonblocking(int step, int[] state) throws MPIException {
        int count = peers.size();
        if (count == 0) {
            return;
        }
        var requests = new Request[count * 2];
        int[][] sending = new int[count][];
        int[][] receiving = new int[count][];
        for (int index = 0; index < count; index++) {
            var peer = peers.get(index);
            sending[index] = packet(step, state, peer.sendVertices());
            receiving[index] = new int[peer.receiveVertices().size() + 1];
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

    private static int[] packet(int step, int[] state, List<Integer> vertices) {
        int[] packet = new int[vertices.size() + 1];
        packet[0] = step;
        for (int index = 0; index < vertices.size(); index++) {
            packet[index + 1] = state[vertices.get(index)];
        }
        return packet;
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
