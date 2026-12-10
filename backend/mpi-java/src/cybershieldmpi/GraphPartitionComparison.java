package cybershieldmpi;

import java.util.LinkedHashMap;
import java.util.Map;

/** Compares deterministic ownership strategies over the same immutable topology. */
public final class GraphPartitionComparison {
    private GraphPartitionComparison() {
    }

    public static Map<GraphPartition.Strategy, GraphPartition> compare(GraphTopology topology, int ranks) {
        if (topology == null || topology.nodes().isEmpty() || ranks < 1 || ranks > 1024) {
            throw new IllegalArgumentException("Comparison requires a nonempty topology and valid rank count.");
        }
        var result = new LinkedHashMap<GraphPartition.Strategy, GraphPartition>();
        result.put(GraphPartition.Strategy.CONTIGUOUS, GraphPartition.contiguous(topology, ranks));
        result.put(GraphPartition.Strategy.ROUND_ROBIN, GraphPartition.roundRobin(topology, ranks));
        result.put(GraphPartition.Strategy.BREADTH_FIRST, GraphPartition.breadthFirst(topology, ranks));
        result.put(GraphPartition.Strategy.DEGREE_AWARE, GraphPartition.degreeAware(topology, ranks));
        result.put(GraphPartition.Strategy.GREEDY_EDGE_CUT, GraphPartition.greedyEdgeCut(topology, ranks));
        return java.util.Collections.unmodifiableMap(result);
    }

    public static void writeCsv(GraphTopology topology, int ranks, java.nio.file.Path destination)
            throws java.io.IOException {
        try (var writer = java.nio.file.Files.newBufferedWriter(destination, java.nio.file.StandardOpenOption.CREATE_NEW)) {
            writer.write("strategy,vertices,ranks,min_vertices,max_vertices,min_degree_load,max_degree_load,cross_edges");
            writer.newLine();
            for (var entry : compare(topology, ranks).entrySet()) {
                var quality = entry.getValue().quality();
                writer.write(entry.getKey() + "," + topology.nodes().size() + "," + ranks + ","
                        + quality.minimumVertices() + "," + quality.maximumVertices() + ","
                        + quality.minimumDegreeLoad() + "," + quality.maximumDegreeLoad() + ","
                        + quality.crossPartitionEdges());
                writer.newLine();
            }
        }
    }
}
