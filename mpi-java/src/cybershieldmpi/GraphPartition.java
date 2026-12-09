package cybershieldmpi;

import java.util.List;

/** Immutable single-owner assignment for every topology vertex. */
public final class GraphPartition {
    public enum Strategy { CONTIGUOUS, ROUND_ROBIN, BREADTH_FIRST, DEGREE_AWARE, GREEDY_EDGE_CUT }

    private final GraphTopology topology;
    private final int ranks;
    private final int[] owners;

    public GraphPartition(GraphTopology topology, int ranks, int[] owners) {
        if (topology == null || ranks < 1 || ranks > 1024 || owners == null || owners.length != topology.nodes().size()) {
            throw new IllegalArgumentException("Partition requires a topology and 1 to 1024 rank owners for every vertex.");
        }
        this.topology = topology;
        this.ranks = ranks;
        this.owners = owners.clone();
        for (int owner : this.owners) {
            if (owner < 0 || owner >= ranks) {
                throw new IllegalArgumentException("Partition owner is outside the communicator.");
            }
        }
    }

    public static GraphPartition contiguous(GraphTopology topology, int ranks) {
        if (topology == null || topology.nodes().isEmpty() || ranks < 1 || ranks > 1024) {
            throw new IllegalArgumentException("Partitioning requires a nonempty topology and 1 to 1024 ranks.");
        }
        int[] owners = new int[topology.nodes().size()];
        for (int vertex = 0; vertex < owners.length; vertex++) {
            owners[vertex] = (int) ((long) vertex * ranks / owners.length);
        }
        return new GraphPartition(topology, ranks, owners);
    }

    public static GraphPartition roundRobin(GraphTopology topology, int ranks) {
        if (topology == null || topology.nodes().isEmpty() || ranks < 1 || ranks > 1024) {
            throw new IllegalArgumentException("Partitioning requires a nonempty topology and 1 to 1024 ranks.");
        }
        int[] owners = new int[topology.nodes().size()];
        for (int vertex = 0; vertex < owners.length; vertex++) {
            owners[vertex] = vertex % ranks;
        }
        return new GraphPartition(topology, ranks, owners);
    }

    public int ranks() { return ranks; }
    public int vertexCount() { return owners.length; }
    public int ownerOf(int vertex) { return owners[java.util.Objects.checkIndex(vertex, owners.length)]; }
    public int[] owners() { return owners.clone(); }
    public GraphTopology topology() { return topology; }

    public List<Integer> vertices(int rank) {
        if (rank < 0 || rank >= ranks) throw new IllegalArgumentException("Rank is outside the communicator.");
        return java.util.stream.IntStream.range(0, owners.length).filter(vertex -> owners[vertex] == rank).boxed().toList();
    }
}
