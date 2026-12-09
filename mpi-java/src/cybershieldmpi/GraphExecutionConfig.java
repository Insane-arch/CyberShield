package cybershieldmpi;

import java.util.Arrays;

/** Validated, bounded integer payload for distributing a topology to MPI ranks. */
public record GraphExecutionConfig(GraphTopology topology, GraphPartition partition, int[] initialState,
        int[] isolated, int[] protectedNodes) {
    private static final int MAGIC = 0x43534731;
    public GraphExecutionConfig {
        if (topology == null || partition == null || partition.topology() != topology || initialState == null
                || isolated == null || protectedNodes == null || initialState.length != topology.nodes().size()) {
            throw new IllegalArgumentException("Graph execution configuration is inconsistent.");
        }
        initialState = initialState.clone();
        isolated = isolated.clone();
        protectedNodes = protectedNodes.clone();
        validateBits(initialState, topology.nodes().size());
        validateIndices(isolated, topology.nodes().size());
        validateIndices(protectedNodes, topology.nodes().size());
    }
    @Override public int[] initialState() { return initialState.clone(); }
    @Override public int[] isolated() { return isolated.clone(); }
    @Override public int[] protectedNodes() { return protectedNodes.clone(); }

    public int[] encode() {
        int[] owners = partition.owners();
        int[] data = new int[6 + initialState.length + owners.length + isolated.length + protectedNodes.length];
        int offset = 0;
        data[offset++] = MAGIC;
        data[offset++] = topology.nodes().size();
        data[offset++] = topology.edges().size();
        data[offset++] = partition.ranks();
        data[offset++] = isolated.length;
        data[offset++] = protectedNodes.length;
        for (int bit : initialState) data[offset++] = bit;
        for (int owner : owners) data[offset++] = owner;
        for (int vertex : isolated) data[offset++] = vertex;
        for (int vertex : protectedNodes) data[offset++] = vertex;
        return data;
    }

    public static GraphExecutionConfig decode(GraphTopology topology, int[] data) {
        if (topology == null || data == null || data.length < 6 || data[0] != MAGIC
                || data[1] != topology.nodes().size() || data[2] != topology.edges().size()
                || data[3] < 1 || data[3] > 1024 || data[4] < 0 || data[5] < 0) {
            throw new IllegalArgumentException("Invalid distributed graph configuration header.");
        }
        long expected = 6L + (long) data[1] * 2 + data[4] + data[5];
        if (expected != data.length) throw new IllegalArgumentException("Graph configuration length mismatch.");
        int offset = 6;
        int[] initial = Arrays.copyOfRange(data, offset, offset + data[1]); offset += data[1];
        int[] owners = Arrays.copyOfRange(data, offset, offset + data[1]); offset += data[1];
        int[] isolated = Arrays.copyOfRange(data, offset, offset + data[4]); offset += data[4];
        int[] protectedNodes = Arrays.copyOfRange(data, offset, data.length);
        return new GraphExecutionConfig(topology, new GraphPartition(topology, data[3], owners), initial,
                isolated, protectedNodes);
    }

    private static void validateBits(int[] values, int size) {
        if (values.length != size) throw new IllegalArgumentException("State length does not match graph.");
        for (int value : values) if (value != 0 && value != 1) throw new IllegalArgumentException("State must be binary.");
    }
    private static void validateIndices(int[] values, int size) {
        boolean[] seen = new boolean[size];
        for (int value : values) {
            if (value < 0 || value >= size || seen[value]) throw new IllegalArgumentException("Invalid or duplicate node index.");
            seen[value] = true;
        }
    }
}
