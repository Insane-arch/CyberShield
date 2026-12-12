package cybershieldmpi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Immutable single-owner assignment for every topology vertex. */
public final class GraphPartition {
    public enum Strategy { CONTIGUOUS, ROUND_ROBIN, BREADTH_FIRST, DEGREE_AWARE, GREEDY_EDGE_CUT }

    private final GraphTopology topology;
    private final int ranks;
    private final int[] owners;
    private final List<List<Integer>> verticesByRank;

    public GraphPartition(GraphTopology topology, int ranks, int[] owners) {
        if (topology == null || ranks < 1 || ranks > 1024 || owners == null || owners.length != topology.nodes().size()) {
            throw new IllegalArgumentException("Partition requires a topology and 1 to 1024 rank owners for every vertex.");
        }
        this.topology = topology;
        this.ranks = ranks;
        this.owners = owners.clone();
        var byRank = new ArrayList<List<Integer>>(ranks);
        for (int rank = 0; rank < ranks; rank++) {
            byRank.add(new ArrayList<>());
        }
        for (int vertex = 0; vertex < this.owners.length; vertex++) {
            int owner = this.owners[vertex];
            if (owner < 0 || owner >= ranks) {
                throw new IllegalArgumentException("Partition owner is outside the communicator.");
            }
            byRank.get(owner).add(vertex);
        }
        verticesByRank = byRank.stream().map(List::copyOf).toList();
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

    public static GraphPartition breadthFirst(GraphTopology topology, int ranks) {
        validate(topology, ranks);
        int size = topology.nodes().size();
        int[] owners = new int[size];
        boolean[] visited = new boolean[size];
        var order = new java.util.ArrayList<Integer>(size);
        for (int root = 0; root < size; root++) {
            if (visited[root]) continue;
            var queue = new java.util.ArrayDeque<Integer>();
            visited[root] = true;
            queue.add(root);
            while (!queue.isEmpty()) {
                int vertex = queue.removeFirst();
                order.add(vertex);
                for (int incidence = 0; incidence < topology.degree(vertex); incidence++) {
                    int neighbour = topology.neighbourAt(vertex, incidence);
                    if (!visited[neighbour]) {
                        visited[neighbour] = true;
                        queue.addLast(neighbour);
                    }
                }
            }
        }
        for (int position = 0; position < order.size(); position++) {
            owners[order.get(position)] = (int) ((long) position * ranks / size);
        }
        return new GraphPartition(topology, ranks, owners);
    }

    public static GraphPartition degreeAware(GraphTopology topology, int ranks) {
        validate(topology, ranks);
        int[] vertices = java.util.stream.IntStream.range(0, topology.nodes().size()).boxed()
                .sorted(java.util.Comparator.<Integer>comparingInt(topology::degree).reversed()
                        .thenComparingInt(Integer::intValue)).mapToInt(Integer::intValue).toArray();
        int[] loads = new int[ranks];
        int[] owners = new int[vertices.length];
        for (int vertex : vertices) {
            int target = 0;
            for (int rank = 1; rank < ranks; rank++) {
                if (loads[rank] < loads[target]) target = rank;
            }
            owners[vertex] = target;
            loads[target] += Math.max(1, topology.degree(vertex));
        }
        return new GraphPartition(topology, ranks, owners);
    }

    public static GraphPartition greedyEdgeCut(GraphTopology topology, int ranks) {
        validate(topology, ranks);
        int size = topology.nodes().size();
        int[] owners = new int[size];
        Arrays.fill(owners, -1);
        int[] loads = new int[ranks];
        var order = java.util.stream.IntStream.range(0, size).boxed()
                .sorted(java.util.Comparator.<Integer>comparingInt(topology::degree).reversed()
                        .thenComparingInt(Integer::intValue)).toList();
        for (int vertex : order) {
            int chosen = 0;
            int chosenCuts = Integer.MAX_VALUE;
            for (int rank = 0; rank < ranks; rank++) {
                int cuts = 0;
                for (int incidence = 0; incidence < topology.degree(vertex); incidence++) {
                    int neighbour = topology.neighbourAt(vertex, incidence);
                    if (owners[neighbour] >= 0 && owners[neighbour] != rank) cuts++;
                }
                if (cuts < chosenCuts || cuts == chosenCuts && loads[rank] < loads[chosen]) {
                    chosen = rank;
                    chosenCuts = cuts;
                }
            }
            owners[vertex] = chosen;
            loads[chosen]++;
        }
        return new GraphPartition(topology, ranks, owners);
    }

    private static void validate(GraphTopology topology, int ranks) {
        if (topology == null || topology.nodes().isEmpty() || ranks < 1 || ranks > 1024) {
            throw new IllegalArgumentException("Partitioning requires a nonempty topology and 1 to 1024 ranks.");
        }
    }

    public int ranks() { return ranks; }
    public int vertexCount() { return owners.length; }
    public int ownerOf(int vertex) { return owners[java.util.Objects.checkIndex(vertex, owners.length)]; }
    public int[] owners() { return owners.clone(); }
    public GraphTopology topology() { return topology; }

    public List<Integer> vertices(int rank) {
        if (rank < 0 || rank >= ranks) throw new IllegalArgumentException("Rank is outside the communicator.");
        return verticesByRank.get(rank);
    }

    public List<Integer> neighboringRanks(int rank) {
        if (rank < 0 || rank >= ranks) throw new IllegalArgumentException("Rank is outside the communicator.");
        var result = new java.util.TreeSet<Integer>();
        for (var edge : topology.edges()) {
            int first = topology.indexOf(edge.sourceNodeId());
            int second = topology.indexOf(edge.targetNodeId());
            int firstOwner = owners[first];
            int secondOwner = owners[second];
            if (firstOwner == rank && secondOwner != rank) result.add(secondOwner);
            if (secondOwner == rank && firstOwner != rank) result.add(firstOwner);
        }
        return List.copyOf(result);
    }

    public List<Integer> boundaryVertices(int rank) {
        if (rank < 0 || rank >= ranks) throw new IllegalArgumentException("Rank is outside the communicator.");
        return vertices(rank).stream().filter(vertex -> {
            for (int index = 0; index < topology.degree(vertex); index++) {
                if (owners[topology.neighbourAt(vertex, index)] != rank) return true;
            }
            return false;
        }).toList();
    }

    public List<Integer> crossPartitionEdges() {
        var edges = new java.util.ArrayList<Integer>();
        for (int index = 0; index < topology.edges().size(); index++) {
            var edge = topology.edges().get(index);
            if (owners[topology.indexOf(edge.sourceNodeId())] != owners[topology.indexOf(edge.targetNodeId())]) {
                edges.add(index);
            }
        }
        return List.copyOf(edges);
    }

    public Quality quality() {
        int minimum = Integer.MAX_VALUE;
        int maximum = 0;
        for (var vertices : verticesByRank) {
            minimum = Math.min(minimum, vertices.size());
            maximum = Math.max(maximum, vertices.size());
        }
        var degrees = new int[ranks];
        for (int vertex = 0; vertex < owners.length; vertex++) {
            degrees[owners[vertex]] += topology.degree(vertex);
        }
        int minimumDegree = Arrays.stream(degrees).min().orElse(0);
        int maximumDegree = Arrays.stream(degrees).max().orElse(0);
        return new Quality(minimum, maximum, minimumDegree, maximumDegree, crossPartitionEdges().size());
    }

    public record Quality(int minimumVertices, int maximumVertices, int minimumDegreeLoad, int maximumDegreeLoad,
            int crossPartitionEdges) {
    }
}
