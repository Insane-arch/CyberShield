package cybershieldmpi;

import java.util.ArrayList;
import java.util.List;

public final class GraphTopologyChecks {
    public static void main(String[] args) {
        var nodes = new ArrayList<>(List.of(new GraphTopology.Node("alpha"), new GraphTopology.Node("beta"),
                new GraphTopology.Node("isolated")));
        var edges = new ArrayList<>(List.of(new GraphTopology.Edge("ab", "alpha", "beta"),
                new GraphTopology.Edge("loop", "beta", "beta"), new GraphTopology.Edge("ba", "beta", "alpha")));
        var topology = new GraphTopology(nodes, edges);
        nodes.clear();
        edges.clear();
        check(topology.nodes().size() == 3 && topology.edges().size() == 3, "Inputs were not defensively copied");
        check(topology.edges().get(1).sourceNodeId().equals(topology.edges().get(1).targetNodeId()),
                "Self-loop was not retained");
        check(topology.indexOf("alpha") == 0 && topology.indexOf("isolated") == 2
                && topology.degree(0) == 2 && topology.degree(1) == 3 && topology.degree(2) == 0
                && topology.neighbourAt(0, 0) == 1 && topology.neighbourAt(0, 1) == 1
                && topology.neighbourAt(1, 0) == 0 && topology.neighbourAt(1, 1) == 1
                && topology.neighbourAt(1, 2) == 0, "Sparse adjacency lost a symmetric incidence");
        rejects(() -> topology.nodes().clear());
        rejects(() -> topology.edges().clear());
        rejects(() -> new GraphTopology(List.of(new GraphTopology.Node("x"), new GraphTopology.Node("x")), List.of()));
        rejects(() -> new GraphTopology(List.of(new GraphTopology.Node("x")),
                List.of(new GraphTopology.Edge("e", "x", "missing"))));
        rejects(() -> new GraphTopology(List.of(new GraphTopology.Node("x")),
                List.of(new GraphTopology.Edge("e", "x", "x"), new GraphTopology.Edge("e", "x", "x"))));
        rejects(() -> new GraphTopology.Node(" "));
        rejects(() -> new GraphTopology.Node("x\ty"));
        rejects(() -> new GraphTopology.Node("x".repeat(129)));
        rejects(() -> new GraphTopology.Edge(" e", "x", "x"));
        rejects(() -> new GraphTopology(null, List.of()));
        System.out.println("PASS: arbitrary topology identities, endpoint validation, self-loop, isolation, and immutability");
    }

    private static void rejects(Runnable invalid) {
        try {
            invalid.run();
        } catch (IllegalArgumentException | UnsupportedOperationException expected) {
            return;
        }
        throw new AssertionError("Invalid or mutable graph topology value was accepted");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
