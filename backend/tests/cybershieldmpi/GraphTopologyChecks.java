package cybershieldmpi;

import java.util.ArrayList;
import java.util.List;

public final class GraphTopologyChecks {
    public static void main(String[] args) throws Exception {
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
        var ring = GraphTopology.ring(17);
        check(ring.nodes().size() == 17 && ring.edges().size() == 17
                && java.util.stream.IntStream.range(0, 17).allMatch(index -> ring.degree(index) == 2)
                && java.util.stream.IntStream.range(0, 17).allMatch(index -> ring.indexOf("n" + index) == index),
                "Ring generation produced a disconnected or irregular cycle");
        check(GraphTopology.ring(17).edges().equals(ring.edges()), "Ring edge IDs or order were not deterministic");
        rejects(() -> GraphTopology.ring(2));
        rejects(() -> GraphTopology.ring(100_001));
        var star = GraphTopology.star(23);
        check(star.nodes().size() == 23 && star.edges().size() == 22 && star.degree(0) == 22
                && java.util.stream.IntStream.range(1, 23).allMatch(index -> star.degree(index) == 1),
                "Star topology has incorrect hub or leaf connectivity");
        check(GraphTopology.star(23).edges().equals(star.edges()), "Star edges were not deterministic");
        rejects(() -> GraphTopology.star(2));
        rejects(() -> GraphTopology.star(100_001));
        var grid = GraphTopology.grid(4, 7);
        check(grid.nodes().size() == 28 && grid.edges().size() == 45
                && grid.degree(grid.indexOf("n0_0")) == 2 && grid.degree(grid.indexOf("n1_1")) == 4
                && grid.degree(grid.indexOf("n3_6")) == 2
                && GraphTopology.grid(4, 7).edges().equals(grid.edges()),
                "Grid dimensions, degrees or deterministic ordering are incorrect");
        check(GraphTopology.grid(1, 5).edges().size() == 4 && GraphTopology.grid(5, 1).edges().size() == 4,
                "One-dimensional grids must remain connected paths");
        rejects(() -> GraphTopology.grid(0, 5));
        rejects(() -> GraphTopology.grid(1, 100_001));
        var tree = GraphTopology.tree(3, 4, 121);
        check(tree.nodes().size() == 121 && tree.edges().size() == 120 && tree.degree(0) == 3
                && tree.degree(tree.indexOf("n1")) == 4 && tree.degree(tree.indexOf("n120")) == 1,
                "Bounded tree does not follow breadth-first parent assignments");
        check(GraphTopology.tree(3, 4, 121).edges().equals(tree.edges()), "Tree ordering is nondeterministic");
        check(GraphTopology.tree(1, 0, 1).nodes().size() == 1, "Depth-zero tree must contain only its root");
        rejects(() -> GraphTopology.tree(4, 5, 100));
        rejects(() -> GraphTopology.tree(0, 3, 100));
        var random = GraphTopology.random(80, 0.08, 731L);
        check(random.nodes().size() == 80 && random.edges().equals(GraphTopology.random(80, 0.08, 731L).edges())
                && random.edges().stream().allMatch(edge -> random.indexOf(edge.sourceNodeId())
                        < random.indexOf(edge.targetNodeId())), "Seeded random topology was not reproducible or canonical");
        check(GraphTopology.random(8, 0, 731L).edges().isEmpty()
                && GraphTopology.random(8, 1, 731L).edges().size() == 28,
                "Random edge probability endpoints are incorrect");
        rejects(() -> GraphTopology.random(0, 0.5, 1));
        rejects(() -> GraphTopology.random(8, Double.NaN, 1));
        var clustered = GraphTopology.clustered(4, 12, 0.25, 5, 991L);
        long interCluster = clustered.edges().stream().filter(edge ->
                Integer.parseInt(edge.sourceNodeId().substring(1)) / 12
                        != Integer.parseInt(edge.targetNodeId().substring(1)) / 12).count();
        check(clustered.nodes().size() == 48 && interCluster == 5
                && clustered.edges().equals(GraphTopology.clustered(4, 12, 0.25, 5, 991L).edges()),
                "Cluster generation lost requested inter-cluster edges or repeatability");
        rejects(() -> GraphTopology.clustered(2, 3, 0.5, 2, 1));
        verifyFileRoundTrip(topology);
        verifyGenerators();
        System.out.println("PASS: arbitrary topology identities, sparse adjacency, generators, import/export and bounds");
    }

    private static void verifyGenerators() {
        var connected = List.of(GraphTopology.ring(31), GraphTopology.star(31), GraphTopology.grid(5, 6),
                GraphTopology.tree(2, 4, 31));
        for (GraphTopology topology : connected) {
            var second = new java.util.ArrayDeque<Integer>();
            var visited = new java.util.HashSet<Integer>();
            second.add(0);
            while (!second.isEmpty()) {
                int node = second.removeFirst();
                if (visited.add(node)) {
                    for (int edge = 0; edge < topology.degree(node); edge++) {
                        second.addLast(topology.neighbourAt(node, edge));
                    }
                }
            }
            check(visited.size() == topology.nodes().size(), "Generated topology is unexpectedly disconnected");
        }
        var topologies = List.of(GraphTopology.ring(31), GraphTopology.star(31), GraphTopology.grid(5, 6),
                GraphTopology.tree(2, 4, 31), GraphTopology.random(31, 0.2, 44),
                GraphTopology.clustered(3, 10, 0.3, 3, 44));
        for (GraphTopology topology : topologies) {
            var first = new java.util.ArrayList<String>();
            var second = new java.util.ArrayList<String>();
            for (int index = 0; index < topology.edges().size(); index++) {
                var edge = topology.edges().get(index);
                first.add(edge.id() + "\t" + edge.sourceNodeId() + "\t" + edge.targetNodeId());
            }
            GraphTopology regenerated = switch (topology.nodes().size()) {
                case 31 -> topology.edges().size() == 31 ? GraphTopology.ring(31)
                        : topology.edges().size() == 30 && topology.degree(0) == 30 ? GraphTopology.star(31)
                        : topology.edges().size() == 30 ? GraphTopology.tree(2, 4, 31)
                        : GraphTopology.random(31, 0.2, 44);
                case 30 -> topology.edges().size() == 40 ? GraphTopology.clustered(3, 10, 0.3, 3, 44)
                        : GraphTopology.grid(5, 6);
                default -> GraphTopology.clustered(3, 10, 0.3, 3, 44);
            };
            for (var edge : regenerated.edges()) {
                second.add(edge.id() + "\t" + edge.sourceNodeId() + "\t" + edge.targetNodeId());
            }
            check(first.equals(second), "Generated topology was not deterministic for " + topology.nodes().size() + " nodes and " + topology.edges().size() + " edges");
        }
    }

    private static void verifyFileRoundTrip(GraphTopology topology) throws Exception {
        java.nio.file.Path file = java.nio.file.Files.createTempFile("cybershield-graph-", ".tsv");
        try {
            java.nio.file.Files.delete(file);
            topology.exportTopology(file);
            byte[] valid = java.nio.file.Files.readAllBytes(file);
            var imported = GraphTopology.importTopology(file, topology.nodes().size(), topology.edges().size(),
                    valid.length);
            check(imported.nodes().equals(topology.nodes()) && imported.edges().equals(topology.edges()),
                    "Topology file round trip changed the graph at exact import limits");
            try {
                GraphTopology.importTopology(file, 2, 10, 4096);
                throw new AssertionError("Topology import ignored node limit");
            } catch (java.io.IOException expected) {
                check(expected.getMessage().contains("node count"), "Wrong node limit diagnostic");
            }
            java.nio.file.Files.writeString(file, "CYBERSHIELD_GRAPH_V1\n1\nN\tdQ\n1\nE\tZQ\tdQ\teA\n");
            try {
                GraphTopology.importTopology(file, 10, 10, 4096);
                throw new AssertionError("Topology import accepted a missing endpoint");
            } catch (java.io.IOException expected) {
                check(expected.getMessage().contains("invalid identities"), "Wrong malformed graph diagnostic");
            }
            java.nio.file.Files.write(file, valid);
            try {
                GraphTopology.importTopology(file, 10, 10, 8);
                throw new AssertionError("Topology import ignored byte limit");
            } catch (java.io.IOException expected) {
                check(expected.getMessage().contains("byte limit"), "Wrong graph byte limit diagnostic");
            }
        } finally {
            java.nio.file.Files.deleteIfExists(file);
        }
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
