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
    private final GraphOperationProfile profile;
    private int[][] previousOutgoing;
    private int[][] previousIncoming;
    private int previousDeltaStep;
    private long sentWords;

    GraphSparseExchange(GraphCommunicationPlan plan, int rank) {
        this(plan, rank, false);
    }

    GraphSparseExchange(GraphCommunicationPlan plan, int rank, boolean compact) {
        this(plan, rank, compact, null);
    }

    GraphSparseExchange(GraphCommunicationPlan plan, int rank, boolean compact, GraphOperationProfile profile) {
        peers = plan.peers(rank);
        this.compact = compact;
        this.profile = profile;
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
            long callStart = startCall();
            var status = MPI.COMM_WORLD.Sendrecv(sending[index], 0, sending[index].length, MPI.INT, peer.rank(), TAG,
                    receiving[index], 0, receiving[index].length, MPI.INT, peer.rank(), TAG);
            record(GraphOperationProfile.Operation.SENDRECV, callStart);
            sentWords += sending[index].length;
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
            long callStart = startCall();
            requests[index] = MPI.COMM_WORLD.Irecv(receiving[index], 0, receiving[index].length,
                    MPI.INT, peer.rank(), TAG);
            record(GraphOperationProfile.Operation.IRECV, callStart);
        }
        for (int index = 0; index < count; index++) {
            long callStart = startCall();
            requests[count + index] = MPI.COMM_WORLD.Isend(sending[index], 0, sending[index].length,
                    MPI.INT, peers.get(index).rank(), TAG);
            record(GraphOperationProfile.Operation.ISEND, callStart);
            sentWords += sending[index].length;
        }
        long callStart = startCall();
        var statuses = Request.Waitall(requests);
        record(GraphOperationProfile.Operation.WAITALL, callStart);
        java.lang.ref.Reference.reachabilityFence(sending);
        for (int index = 0; index < count; index++) {
            if (statuses[index].Get_count(MPI.INT) != receiving[index].length) {
                throw new IllegalStateException("Sparse boundary message length mismatch.");
            }
            apply(step, state, peers.get(index).receiveVertices(), receiving[index]);
        }
    }

    void changedOnly(int step, int[] state) throws MPIException {
        if (compact || step < 1 || step != previousDeltaStep + 1) {
            throw new IllegalArgumentException("Delta exchange requires consecutive steps and word buffers.");
        }
        int count = peers.size();
        boolean initial = previousDeltaStep == 0;
        if (initial) {
            previousOutgoing = new int[count][];
            previousIncoming = new int[count][];
        }
        for (int index = 0; index < count; index++) {
            var peer = peers.get(index);
            if (initial) {
                previousOutgoing[index] = new int[peer.sendVertices().size()];
                previousIncoming[index] = new int[peer.receiveVertices().size()];
            }
            long callStart = startCall();
            requests[index] = MPI.COMM_WORLD.Irecv(receiving[index], 0, receiving[index].length,
                    MPI.INT, peer.rank(), TAG);
            record(GraphOperationProfile.Operation.IRECV, callStart);
        }
        for (int index = 0; index < count; index++) {
            var peer = peers.get(index);
            int[] packet = sending[index];
            packet[0] = step;
            int words = 1;
            for (int position = 0; position < peer.sendVertices().size(); position++) {
                int value = state[peer.sendVertices().get(position)];
                if (value != 0 && value != 1) {
                    throw new IllegalStateException("Sparse boundary state must be binary.");
                }
                if (initial || previousOutgoing[index][position] != value) {
                    packet[words++] = (position << 1) | value;
                    previousOutgoing[index][position] = value;
                }
            }
            long callStart = startCall();
            requests[count + index] = MPI.COMM_WORLD.Isend(packet, 0, words, MPI.INT, peer.rank(), TAG);
            record(GraphOperationProfile.Operation.ISEND, callStart);
            sentWords += words;
        }
        if (count != 0) {
            long callStart = startCall();
            var statuses = Request.Waitall(requests);
            record(GraphOperationProfile.Operation.WAITALL, callStart);
            java.lang.ref.Reference.reachabilityFence(sending);
            for (int index = 0; index < count; index++) {
                var peer = peers.get(index);
                int words = statuses[index].Get_count(MPI.INT);
                int[] packet = receiving[index];
                int[] incoming = previousIncoming[index];
                if (words < 1 || words > packet.length || packet[0] != step || (initial && words != packet.length)) {
                    throw new IllegalStateException("Invalid sparse delta message header.");
                }
                int lastPosition = -1;
                for (int word = 1; word < words; word++) {
                    int position = packet[word] >>> 1;
                    if (position <= lastPosition || position >= incoming.length) {
                        throw new IllegalStateException("Invalid sparse delta vertex order.");
                    }
                    incoming[position] = packet[word] & 1;
                    lastPosition = position;
                }
                for (int position = 0; position < incoming.length; position++) {
                    state[peer.receiveVertices().get(position)] = incoming[position];
                }
            }
        }
        previousDeltaStep = step;
    }

    long sentWords() {
        return sentWords;
    }

    private long startCall() {
        return profile == null ? 0 : System.nanoTime();
    }

    private void record(GraphOperationProfile.Operation operation, long callStart) {
        if (profile != null) {
            profile.record(operation, callStart);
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
