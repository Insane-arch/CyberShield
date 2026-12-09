package cybershieldmpi;

import java.util.List;

public final class GraphMpiEngineChecks {
    public static void main(String[] args) {
        var topology = GraphTopology.ring(13);
        var partition = GraphPartition.roundRobin(topology, 5);
        int[] seed = new int[13]; seed[0] = 1;
        var config = new GraphExecutionConfig(topology, partition, seed, new int[0], new int[0]);
        int[] reference = seed;
        var expected = new GraphReference(topology, List.of(0), List.of(), List.of());
        for (int step = 0; step < 7; step++) {
            int[] gathered = new int[13];
            for (int rank = 0; rank < 5; rank++) {
                int[] local = GraphMpiEngine.advance(config, rank, reference);
                for (int vertex : partition.vertices(rank)) gathered[vertex] = local[vertex];
            }
            expected.runStep();
            check(java.util.Arrays.equals(gathered, expected.state()), "Collective graph step diverged at " + step);
            reference = gathered;
        }
        check(GraphMpiEngine.changedCount(seed, reference) == 12, "Collective changed-node count is wrong");
        System.out.println("PASS: five-rank collective kernel matches the sequential ring reference each step");
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
