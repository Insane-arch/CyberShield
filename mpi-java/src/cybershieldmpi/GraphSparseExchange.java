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
    private final boolean compact;

    GraphSparseExchange(GraphCommunicationPlan plan, int rank) {
        this(plan, rank, false);
    }

    GraphSparseExchange(GraphCommunicationPlan plan, int rank, boolean compact) {
        peers = plan.peers(rank);
        this.compact = compact;
        sending = new int[peers.size()][];
        receiving = new int[peers.size()][];
        requests = new Request[peers.size() * 2];
        for (int index = 0; index < peers.size(); index++) {
            sending[index] = new int[packetWords(peers.get(index).sendVertices().size())];
            receiving[index] = new int[packetWords(peers.get(index).receiveVertices().size())];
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

    private int packetWords(int vertices) {
        return 1 + (compact ? (vertices + 31) / 32 : vertices);
    }

    private void pack(int step, int[] state, List<Integer> vertices, int[] packet) {
        packet[0] = step;
        if (compact) {
            java.util.Arrays.fill(packet, 1, packet.length, 0);
        }
        for (int index = 0; index < vertices.size(); index++) {
            int value = state[vertices.get(index)];
            if (value != 0 && value != 1) {
                throw new IllegalStateException("Sparse boundary state must be binary.");
            }
            if (compact) {
                packet[1 + index / 32] |= value << (index % 32);
            } else {
                packet[index + 1] = value;
            }
        }
    }

    private void apply(int step, int[] state, List<Integer> vertices, int[] packet) {
        if (packet[0] != step) {
            throw new IllegalStateException("Sparse boundary message step mismatch.");
        }
        int usedBits = vertices.size() % 32;
        if (compact && usedBits != 0 && (packet[packet.length - 1] >>> usedBits) != 0) {
            throw new IllegalStateException("Sparse boundary message contains nonzero padding.");
        }
        for (int index = 0; index < vertices.size(); index++) {
            int value = compact ? (packet[1 + index / 32] >>> (index % 32)) & 1 : packet[index + 1];
            if (value != 0 && value != 1) {
                throw new IllegalStateException("Sparse boundary state must be binary.");
            }
            state[vertices.get(index)] = value;
        }
    }
}
