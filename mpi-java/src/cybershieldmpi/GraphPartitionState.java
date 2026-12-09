package cybershieldmpi;

/** Double-buffered synchronous infection state for vertices assigned to one rank. */
public final class GraphPartitionState {
    private final GraphPartition partition;
    private final int rank;
    private final int[] vertices;
    private final int[] localIndex;
    private int[] current;
    private int[] next;

    public GraphPartitionState(GraphPartition partition, int rank, int[] initialState) {
        if (partition == null || rank < 0 || rank >= partition.ranks()
                || initialState == null || initialState.length != partition.vertexCount()) {
            throw new IllegalArgumentException("Local graph state does not match its owner partition.");
        }
        this.partition = partition;
        this.rank = rank;
        var owned = partition.vertices(rank);
        vertices = owned.stream().mapToInt(Integer::intValue).toArray();
        localIndex = new int[partition.vertexCount()];
        java.util.Arrays.fill(localIndex, -1);
        for (int index = 0; index < vertices.length; index++) localIndex[vertices[index]] = index;
        current = new int[vertices.length];
        next = new int[vertices.length];
        for (int vertex = 0; vertex < initialState.length; vertex++) {
            if (initialState[vertex] != 0 && initialState[vertex] != 1) {
                throw new IllegalArgumentException("Graph infection state must be binary.");
            }
            if (localIndex[vertex] >= 0) current[localIndex[vertex]] = initialState[vertex];
        }
    }

    public int[] vertices() { return vertices.clone(); }
    public int[] snapshot() { return current.clone(); }
    public int compromisedCount() { return java.util.Arrays.stream(current).sum(); }
    public int stateOf(int vertex) {
        if (vertex < 0 || vertex >= localIndex.length || localIndex[vertex] < 0) {
            throw new IllegalArgumentException("Vertex is not owned by this rank.");
        }
        return current[localIndex[vertex]];
    }

    public void advance(int[] exchangedGlobal) {
        if (exchangedGlobal == null || exchangedGlobal.length != partition.vertexCount()) {
            throw new IllegalArgumentException("Exchange state must contain every topology vertex.");
        }
        for (int vertex : vertices) {
            int value = current[localIndex[vertex]];
            if (value != 0 && value != 1) throw new IllegalStateException("Local infection state is invalid.");
            boolean infected = value == 1;
            if (!infected) {
                for (int edge = 0; edge < partition.topology().degree(vertex); edge++) {
                    int neighbour = partition.topology().neighbourAt(vertex, edge);
                    if (exchangedGlobal[neighbour] != 0 && exchangedGlobal[neighbour] != 1) {
                        throw new IllegalArgumentException("Exchanged infection state must be binary.");
                    }
                    if (exchangedGlobal[neighbour] == 1) { infected = true; break; }
                }
            }
            next[localIndex[vertex]] = infected ? 1 : 0;
        }
        int[] previous = current;
        current = next;
        next = previous;
    }
}
