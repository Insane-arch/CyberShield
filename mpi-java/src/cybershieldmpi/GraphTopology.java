package cybershieldmpi;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Immutable arbitrary graph structure with validated, stable string identities. */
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

    public GraphTopology(List<Node> nodes, List<Edge> edges) {
        if (nodes == null || edges == null) {
            throw new IllegalArgumentException("Graph node and edge lists are required.");
        }
        this.nodes = List.copyOf(nodes);
        this.edges = List.copyOf(edges);
        Set<String> nodeIds = new HashSet<>();
        for (Node node : this.nodes) {
            if (!nodeIds.add(node.id())) {
                throw new IllegalArgumentException("Duplicate node identity: " + node.id());
            }
        }
        Set<String> edgeIds = new HashSet<>();
        for (Edge edge : this.edges) {
            if (!edgeIds.add(edge.id())) {
                throw new IllegalArgumentException("Duplicate edge identity: " + edge.id());
            }
            if (!nodeIds.contains(edge.sourceNodeId()) || !nodeIds.contains(edge.targetNodeId())) {
                throw new IllegalArgumentException("Edge endpoints must identify nodes in this topology.");
            }
        }
    }

    public List<Node> nodes() {
        return nodes;
    }

    public List<Edge> edges() {
        return edges;
    }

    private static void validateIdentity(String identity, String kind) {
        if (identity == null || identity.isBlank() || !identity.equals(identity.strip()) || identity.length() > 128
                || identity.codePoints().anyMatch(codePoint -> Character.isISOControl(codePoint)
                        || Character.getType(codePoint) == Character.SURROGATE)) {
            throw new IllegalArgumentException(kind + " identity must be trimmed, nonblank, and at most 128 characters without controls.");
        }
    }
}
