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
            int[] vertices = partition.vertices(rank).stream().mapToInt(Integer::intValue).toArray();
            if (rankStates[rank] == null || rankStates[rank].length != vertices.length) {
                throw new IllegalArgumentException("Rank-local snapshot has an invalid length.");
            }
            for (int index = 0; index < vertices.length; index++) {
                int vertex = vertices[index];
                int value = rankStates[rank][index];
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
