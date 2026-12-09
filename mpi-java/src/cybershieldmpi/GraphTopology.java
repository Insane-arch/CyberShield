package cybershieldmpi;

import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Immutable undirected topology with validated identities and compressed sparse adjacency. */
public final class GraphTopology {
    public record Node(String id) {
        public Node {
            validateIdentity(id, "Node");
        }
    }

    public record Edge(String id, String sourceNodeId, String targetNodeId) {
        public Edge {
            validateIdentity(id, "Edge");
            validateIdentity(sourceNodeId, "Source node");
            validateIdentity(targetNodeId, "Target node");
        }
    }

    private final List<Node> nodes;
    private final List<Edge> edges;
    private final Map<String, Integer> indices;
    private final int[] offsets;
    private final int[] neighbours;

    public GraphTopology(List<Node> nodes, List<Edge> edges) {
        if (nodes == null || edges == null) {
            throw new IllegalArgumentException("Graph node and edge lists are required.");
        }
        this.nodes = List.copyOf(nodes);
        this.edges = List.copyOf(edges);
        var nodeIds = new HashMap<String, Integer>();
        for (int index = 0; index < this.nodes.size(); index++) {
            Node node = this.nodes.get(index);
            if (nodeIds.putIfAbsent(node.id(), index) != null) {
                throw new IllegalArgumentException("Duplicate node identity: " + node.id());
            }
        }
        indices = Map.copyOf(nodeIds);
        offsets = new int[this.nodes.size() + 1];
        Set<String> edgeIds = new HashSet<>();
        for (Edge edge : this.edges) {
            if (!edgeIds.add(edge.id())) {
                throw new IllegalArgumentException("Duplicate edge identity: " + edge.id());
            }
            int first = indexOf(edge.sourceNodeId());
            int second = indexOf(edge.targetNodeId());
            offsets[first + 1]++;
            if (first != second) {
                offsets[second + 1]++;
            }
        }
        for (int index = 1; index < offsets.length; index++) {
            offsets[index] = Math.addExact(offsets[index - 1], offsets[index]);
        }
        neighbours = new int[offsets[this.nodes.size()]];
        int[] next = offsets.clone();
        for (Edge edge : this.edges) {
            int first = indexOf(edge.sourceNodeId());
            int second = indexOf(edge.targetNodeId());
            neighbours[next[first]++] = second;
            if (first != second) {
                neighbours[next[second]++] = first;
            }
        }
    }

    public static GraphTopology ring(int size) {
        if (size < 3 || size > 100_000) {
            throw new IllegalArgumentException("Ring size must be between 3 and 100000 nodes.");
        }
        var nodes = new java.util.ArrayList<Node>(size);
        var edges = new java.util.ArrayList<Edge>(size);
        for (int index = 0; index < size; index++) {
            nodes.add(new Node("n" + index));
            edges.add(new Edge("e" + index, "n" + index, "n" + ((index + 1) % size)));
        }
        return new GraphTopology(nodes, edges);
    }

    public static GraphTopology star(int size) {
        if (size < 3 || size > 100_000) {
            throw new IllegalArgumentException("Star size must be between 3 and 100000 nodes.");
        }
        var nodes = new java.util.ArrayList<Node>(size);
        var edges = new java.util.ArrayList<Edge>(size - 1);
        nodes.add(new Node("hub"));
        for (int index = 1; index < size; index++) {
            String leaf = "n" + index;
            nodes.add(new Node(leaf));
            edges.add(new Edge("e" + index, "hub", leaf));
        }
        return new GraphTopology(nodes, edges);
    }

    public static GraphTopology grid(int rows, int columns) {
        if (rows < 1 || columns < 1 || (long) rows * columns > 100_000) {
            throw new IllegalArgumentException("Grid dimensions must be positive and contain at most 100000 nodes.");
        }
        int size = rows * columns;
        var nodes = new java.util.ArrayList<Node>(size);
        var edges = new java.util.ArrayList<Edge>();
        for (int row = 0; row < rows; row++) {
            for (int column = 0; column < columns; column++) {
                int index = row * columns + column;
                nodes.add(new Node("n" + row + "_" + column));
                if (column + 1 < columns) {
                    edges.add(new Edge("h" + index, "n" + row + "_" + column,
                            "n" + row + "_" + (column + 1)));
                }
                if (row + 1 < rows) {
                    edges.add(new Edge("v" + index, "n" + row + "_" + column,
                            "n" + (row + 1) + "_" + column));
                }
            }
        }
        return new GraphTopology(nodes, edges);
    }

    public static GraphTopology tree(int branchingFactor, int depth, int maximumNodes) {
        if (branchingFactor < 1 || branchingFactor > 16 || depth < 0 || depth > 20
                || maximumNodes < 1 || maximumNodes > 100_000) {
            throw new IllegalArgumentException("Tree branching, depth or node limit is outside supported bounds.");
        }
        int size = 1;
        long levelSize = 1;
        for (int level = 1; level <= depth; level++) {
            levelSize *= branchingFactor;
            if (levelSize > maximumNodes - size) {
                throw new IllegalArgumentException("Requested tree exceeds its node limit.");
            }
            size += (int) levelSize;
        }
        var nodes = new java.util.ArrayList<Node>(size);
        var edges = new java.util.ArrayList<Edge>(size - 1);
        for (int index = 0; index < size; index++) {
            nodes.add(new Node("n" + index));
            if (index > 0) {
                edges.add(new Edge("e" + index, "n" + ((index - 1) / branchingFactor), "n" + index));
            }
        }
        return new GraphTopology(nodes, edges);
    }

    public static GraphTopology random(int size, double probability, long seed) {
        if (size < 1 || size > 1_000 || !Double.isFinite(probability) || probability < 0 || probability > 1) {
            throw new IllegalArgumentException("Random graph requires 1 to 1000 nodes and edge probability in [0,1].");
        }
        var nodes = new java.util.ArrayList<Node>(size);
        var edges = new java.util.ArrayList<Edge>();
        var random = new java.util.SplittableRandom(seed);
        for (int index = 0; index < size; index++) {
            nodes.add(new Node("n" + index));
        }
        for (int first = 0; first < size; first++) {
            for (int second = first + 1; second < size; second++) {
                if (random.nextDouble() < probability) {
                    edges.add(new Edge("e" + first + "_" + second, "n" + first, "n" + second));
                }
            }
        }
        return new GraphTopology(nodes, edges);
    }

    public static GraphTopology clustered(int clusters, int nodesPerCluster, double intraProbability,
            int interClusterEdges, long seed) {
        if (clusters < 2 || clusters > 100 || nodesPerCluster < 1 || nodesPerCluster > 1_000
                || (long) clusters * nodesPerCluster > 10_000 || !Double.isFinite(intraProbability)
                || intraProbability < 0 || intraProbability > 1 || interClusterEdges < 1
                || interClusterEdges > clusters * (clusters - 1) / 2) {
            throw new IllegalArgumentException("Cluster count, size, density or inter-cluster connectivity is invalid.");
        }
        int size = clusters * nodesPerCluster;
        var nodes = new java.util.ArrayList<Node>(size);
        var edges = new java.util.ArrayList<Edge>();
        var random = new java.util.SplittableRandom(seed);
        for (int index = 0; index < size; index++) {
            nodes.add(new Node("n" + index));
        }
        for (int cluster = 0; cluster < clusters; cluster++) {
            int start = cluster * nodesPerCluster;
            int end = start + nodesPerCluster;
            for (int first = start; first < end; first++) {
                for (int second = first + 1; second < end; second++) {
                    if (random.nextDouble() < intraProbability) {
                        edges.add(new Edge("e" + first + "_" + second, "n" + first, "n" + second));
                    }
                }
            }
        }
        int added = 0;
        while (added < interClusterEdges) {
            int firstCluster = random.nextInt(clusters);
            int secondCluster = random.nextInt(clusters - 1);
            if (secondCluster >= firstCluster) {
                secondCluster++;
            }
            int first = firstCluster * nodesPerCluster + random.nextInt(nodesPerCluster);
            int second = secondCluster * nodesPerCluster + random.nextInt(nodesPerCluster);
            String id = "x" + Math.min(first, second) + "_" + Math.max(first, second);
            if (edges.stream().noneMatch(edge -> edge.id().equals(id))) {
                edges.add(new Edge(id, "n" + first, "n" + second));
                added++;
            }
        }
        return new GraphTopology(nodes, edges);
    }

    public List<Node> nodes() {
        return nodes;
    }

    public List<Edge> edges() {
        return edges;
    }

    public int indexOf(String identity) {
        Integer index = indices.get(identity);
        if (index == null) {
            throw new IllegalArgumentException("Unknown node identity: " + identity);
        }
        return index;
    }

    /** Parallel edges are separate incidences. A self-loop contributes one incidence. */
    public int degree(int node) {
        java.util.Objects.checkIndex(node, nodes.size());
        return offsets[node + 1] - offsets[node];
    }

    public int neighbourAt(int node, int incidence) {
        return neighbours[offsets[node] + java.util.Objects.checkIndex(incidence, degree(node))];
    }

    private static void validateIdentity(String identity, String kind) {
        if (identity == null || identity.isBlank() || !identity.equals(identity.strip()) || identity.length() > 128
                || identity.codePoints().anyMatch(codePoint -> Character.isISOControl(codePoint)
                        || Character.getType(codePoint) == Character.SURROGATE)) {
            throw new IllegalArgumentException(kind + " identity must be trimmed, nonblank, and at most 128 characters without controls.");
        }
    }
}
