package cybershieldmpi;

/** Validates partition snapshots and constructs a complete global state. */
public final class GraphStateAggregation {
    private GraphStateAggregation() {
    }

    public static int[] gather(GraphPartition partition, int[][] rankStates) {
        if (partition == null || rankStates == null || rankStates.length != partition.ranks()) {
            throw new IllegalArgumentException("Rank snapshots do not match graph partition count.");
        }
        int[] global = new int[partition.vertexCount()];
        boolean[] seen = new boolean[global.length];
        for (int rank = 0; rank < rankStates.length; rank++) {
            var vertices = partition.vertices(rank);
            int[] snapshot = rankStates[rank];
            if (snapshot == null || snapshot.length != vertices.size()) {
                throw new IllegalArgumentException("Rank-local snapshot has an invalid length.");
            }
            int index = 0;
            for (int vertex : vertices) {
                int value = snapshot[index++];
                if (seen[vertex] || value != 0 && value != 1) {
                    throw new IllegalArgumentException("Snapshot has duplicate ownership or nonbinary state.");
                }
                global[vertex] = value;
                seen[vertex] = true;
            }
        }
        for (boolean present : seen) if (!present) throw new IllegalArgumentException("Snapshot omitted a graph vertex.");
        return global;
    }

    public static int compromisedCount(int[] globalState) {
        if (globalState == null) throw new IllegalArgumentException("Global state is required.");
        int total = 0;
        for (int value : globalState) {
            if (value != 0 && value != 1) throw new IllegalArgumentException("Graph state must be binary.");
            total += value;
        }
        return total;
    }
}
