package cybershieldmpi;

import mpi.MPI;

public final class GraphSparseExchangeChecks {
    public static void main(String[] args) throws Exception {
        MPI.Init(args);
        try {
            int rank = MPI.COMM_WORLD.Rank();
            int ranks = MPI.COMM_WORLD.Size();
            for (var topology : java.util.List.of(GraphTopology.ring(19), GraphTopology.star(171),
                    GraphTopology.grid(1, 3), GraphTopology.random(8, 0, 17))) {
                var partition = GraphPartition.roundRobin(topology, ranks);
                if (topology.edges().isEmpty() && !new GraphCommunicationPlan(partition).peers(rank).isEmpty()) {
                    throw new AssertionError("A graph without edges produced a boundary peer.");
                }
                verify(partition, rank, false);
                verify(partition, rank, true);
                verifyDelta(partition, rank);
            }
            if (rank == 0) {
                System.out.println("SPARSE MPI PASS");
            }
        } finally {
            MPI.Finalize();
        }
    }

    private static void verifyDelta(GraphPartition partition, int rank) throws Exception {
        var plan = new GraphCommunicationPlan(partition);
        var exchange = new GraphSparseExchange(plan, rank);
        for (int step = 1; step <= 6; step++) {
            int[] state = new int[partition.vertexCount()];
            java.util.Arrays.fill(state, -1);
            for (int vertex : partition.vertices(rank)) {
                state[vertex] = vertex % 3 < step / 2 ? 1 : 0;
            }
            exchange.changedOnly(step, state);
            for (var peer : plan.peers(rank)) {
                for (int vertex : peer.receiveVertices()) {
                    if (state[vertex] != (vertex % 3 < step / 2 ? 1 : 0)) {
                        throw new AssertionError("Incorrect delta state at step " + step + " for vertex " + vertex);
                    }
                }
            }
        }
    }

    private static void verify(GraphPartition partition, int rank, boolean compact) throws Exception {
        var plan = new GraphCommunicationPlan(partition);
        var exchange = new GraphSparseExchange(plan, rank, compact);
        for (int step = 1; step <= 6; step++) {
            int[] state = new int[partition.vertexCount()];
            java.util.Arrays.fill(state, -1);
            for (int vertex : partition.vertices(rank)) {
                state[vertex] = (vertex + step) % 2;
            }
            if (step <= 3) {
                exchange.blocking(step, state);
            } else {
                exchange.nonblocking(step, state);
            }
            for (var peer : plan.peers(rank)) {
                for (int vertex : peer.receiveVertices()) {
                    if (state[vertex] != (vertex + step) % 2) {
                        throw new AssertionError("Incorrect boundary state at step " + step + " for vertex " + vertex);
                    }
                }
            }
        }
    }
}
