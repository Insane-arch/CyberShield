package cybershieldmpi;

import java.util.Arrays;

public final class GraphPartitionChecks {
    public static void main(String[] args) {
        var graph = GraphTopology.grid(3, 4);
        int[] owners = {0, 0, 1, 1, 0, 0, 1, 1, 2, 2, 3, 3};
        var partition = new GraphPartition(graph, 4, owners);
        var contiguous = GraphPartition.contiguous(graph, 5);
        check(Arrays.equals(contiguous.owners(), new int[] {0, 0, 0, 1, 1, 2, 2, 2, 3, 3, 4, 4}),
                "Contiguous partition does not balance successive vertices");
        check(Arrays.equals(GraphPartition.contiguous(graph, 5).owners(), contiguous.owners()),
                "Contiguous partition changed across runs");
        var roundRobin = GraphPartition.roundRobin(graph, 5);
        check(Arrays.equals(roundRobin.owners(), new int[] {0, 1, 2, 3, 4, 0, 1, 2, 3, 4, 0, 1})
                && Arrays.equals(GraphPartition.roundRobin(graph, 5).owners(), roundRobin.owners()),
                "Round-robin partition is incorrect or nondeterministic");
        var breadthFirst = GraphPartition.breadthFirst(GraphTopology.ring(12), 3);
        check(Arrays.equals(breadthFirst.owners(), GraphPartition.breadthFirst(GraphTopology.ring(12), 3).owners())
                && breadthFirst.vertices(0).size() == 4 && breadthFirst.vertices(1).size() == 4
                && breadthFirst.vertices(2).size() == 4,
                "Breadth-first partition did not traverse components reproducibly or balance counts");
        var disconnected = GraphPartition.breadthFirst(GraphTopology.random(12, 0, 1), 3);
        check(Arrays.stream(disconnected.owners()).allMatch(owner -> owner >= 0 && owner < 3),
                "Breadth-first partition omitted isolated components");
        var degreeAware = GraphPartition.degreeAware(GraphTopology.star(20), 4);
        check(degreeAware.ownerOf(0) == 0
                && Arrays.stream(degreeAware.owners()).distinct().count() == 4
                && Arrays.equals(degreeAware.owners(), GraphPartition.degreeAware(GraphTopology.star(20), 4).owners()),
                "Degree-aware strategy did not place the hub first or balance reproducibly");
        var greedyGraph = GraphTopology.grid(8, 8);
        var contiguousGrid = GraphPartition.contiguous(greedyGraph, 4);
        var greedy = GraphPartition.greedyEdgeCut(greedyGraph, 4);
        check(Arrays.equals(greedy.owners(), GraphPartition.greedyEdgeCut(greedyGraph, 4).owners())
                && countCuts(greedy) <= countCuts(contiguousGrid),
                "Greedy assignment is nondeterministic or increases cuts on the regular grid");
        var cutGraph = GraphTopology.ring(8);
        var cutPartition = new GraphPartition(cutGraph, 3, new int[] {0, 0, 0, 1, 1, 1, 2, 2});
        check(cutPartition.crossPartitionEdges().size() == 3
                && cutPartition.neighboringRanks(0).equals(java.util.List.of(1, 2))
                && cutPartition.boundaryVertices(0).equals(java.util.List.of(0, 2)),
                "Cross-rank edge, neighbor or local boundary discovery is incorrect");
        check(cutPartition.quality().minimumVertices() == 2 && cutPartition.quality().maximumVertices() == 3
                && cutPartition.quality().minimumDegreeLoad() == 4 && cutPartition.quality().maximumDegreeLoad() == 6
                && cutPartition.quality().crossPartitionEdges() == 3,
                "Partition quality metrics disagree with vertex and edge enumeration");
        var strategies = GraphPartitionComparison.compare(greedyGraph, 4);
        check(strategies.size() == GraphPartition.Strategy.values().length
                && strategies.values().stream().allMatch(item -> item.topology() == greedyGraph
                        && item.ranks() == 4 && item.vertexCount() == 64),
                "Strategy comparison changed the equivalent graph workload");
        try {
            var csv = java.nio.file.Files.createTempFile("partition-comparison-", ".csv");
            java.nio.file.Files.delete(csv);
            GraphPartitionComparison.writeCsv(greedyGraph, 4, csv);
            check(java.nio.file.Files.readAllLines(csv).size() == 6, "Comparison CSV omitted a strategy");
            java.nio.file.Files.delete(csv);
        } catch (java.io.IOException error) {
            throw new AssertionError("Comparison CSV could not be written", error);
        }
        verifyGeneratedInvariants();
        var small = GraphTopology.grid(1, 3);
        for (var policy : GraphPartition.Strategy.values()) {
            var overpartitioned = strategy(small, 5, policy);
            var assigned = java.util.stream.IntStream.range(0, 5)
                    .mapToObj(overpartitioned::vertices).flatMap(java.util.List::stream).sorted().toList();
            check(assigned.equals(java.util.List.of(0, 1, 2))
                    && overpartitioned.quality().minimumVertices() == 0,
                    "Partition lost vertices or empty ranks under " + policy);
        }
        try {
            partition.vertices(0).clear();
            throw new AssertionError("A caller altered the partition's vertex index.");
        } catch (UnsupportedOperationException expected) {
            check(partition.vertices(0).equals(java.util.List.of(0, 1, 4, 5)),
                    "Rank-local vertex order or membership changed.");
        }
        owners[0] = 3;
        check(partition.ownerOf(0) == 0 && partition.vertices(3).equals(java.util.List.of(10, 11)),
                "Owner assignment was not immutable or queryable");
        check(Arrays.equals(partition.owners(), new int[] {0, 0, 1, 1, 0, 0, 1, 1, 2, 2, 3, 3}),
                "Owner snapshot changed unexpectedly");
        rejects(() -> new GraphPartition(graph, 2, new int[11]));
        rejects(() -> new GraphPartition(graph, 2, new int[] {0, 0, 1, 1, 0, 0, 1, 1, 2, 2, 0, 0}));
        rejects(() -> partition.ownerOf(-1));
        rejects(() -> partition.ownerOf(12));
        rejects(() -> partition.vertices(4));
        System.out.println("PASS: immutable graph owner assignment and range validation");
    }

    private static void verifyGeneratedInvariants() {
        var topologies = java.util.List.of(GraphTopology.ring(37), GraphTopology.star(37),
                GraphTopology.grid(6, 7), GraphTopology.tree(2, 5, 63),
                GraphTopology.random(37, 0.18, 1234), GraphTopology.clustered(4, 12, 0.2, 4, 1234));
        for (var topology : topologies) {
            for (int ranks = 1; ranks <= 9; ranks++) {
                for (var strategy : GraphPartition.Strategy.values()) {
                    var partition = strategy(topology, ranks, strategy);
                    var seen = new java.util.HashSet<Integer>();
                    for (int rank = 0; rank < ranks; rank++) {
                        for (int vertex : partition.vertices(rank)) {
                            check(seen.add(vertex) && partition.ownerOf(vertex) == rank,
                                    "Generated partition duplicates or misassigns a vertex");
                        }
                    }
                    check(seen.size() == topology.nodes().size()
                            && partition.crossPartitionEdges().size() == partition.quality().crossPartitionEdges(),
                            "Generated partition omitted vertices or misreported edges");
                }
            }
        }
    }

    private static GraphPartition strategy(GraphTopology topology, int ranks, GraphPartition.Strategy strategy) {
        return switch (strategy) {
            case CONTIGUOUS -> GraphPartition.contiguous(topology, ranks);
            case ROUND_ROBIN -> GraphPartition.roundRobin(topology, ranks);
            case BREADTH_FIRST -> GraphPartition.breadthFirst(topology, ranks);
            case DEGREE_AWARE -> GraphPartition.degreeAware(topology, ranks);
            case GREEDY_EDGE_CUT -> GraphPartition.greedyEdgeCut(topology, ranks);
        };
    }

    private static int countCuts(GraphPartition partition) {
        int cuts = 0;
        for (var edge : partition.topology().edges()) {
            if (partition.ownerOf(partition.topology().indexOf(edge.sourceNodeId()))
                    != partition.ownerOf(partition.topology().indexOf(edge.targetNodeId()))) cuts++;
        }
        return cuts;
    }

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException | IndexOutOfBoundsException expected) { return; }
        throw new AssertionError("Invalid partition input was accepted");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
