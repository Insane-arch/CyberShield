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
        int[][] localStates = new int[5][];
        for (int rank = 0; rank < 5; rank++) {
            var rankVertices = partition.vertices(rank);
            localStates[rank] = new int[rankVertices.size()];
            for (int index = 0; index < rankVertices.size(); index++) {
                localStates[rank][index] = reference[rankVertices.get(index)];
            }
        }
        int[] gathered = GraphStateAggregation.gather(partition, localStates);
        check(java.util.Arrays.equals(gathered, reference)
                && GraphStateAggregation.compromisedCount(gathered) == 13,
                "Global state gather or compromised reduction failed");
        try {
            GraphStateAggregation.gather(partition, java.util.Arrays.copyOf(localStates, 4));
            throw new AssertionError("Incomplete rank gather was accepted");
        } catch (IllegalArgumentException expectedFailure) {
            check(expectedFailure.getMessage().contains("count"), "Wrong rank gather diagnostic");
        }
        var defendedConfig = new GraphExecutionConfig(topology, partition, seed, new int[] {6}, new int[] {1});
        int[] defended = new int[13];
        for (int rank = 0; rank < 5; rank++) {
            int[] local = GraphMpiEngine.advance(defendedConfig, rank, seed);
            for (int vertex : partition.vertices(rank)) defended[vertex] = local[vertex];
        }
        var defendedReference = new GraphReference(topology, List.of(0), List.of(6), List.of(1));
        defendedReference.runStep();
        check(java.util.Arrays.equals(defended, defendedReference.state()),
                "Distributed graph defense semantics disagree with sequential reference");
        var stopped = new GraphReference(GraphTopology.ring(9), List.of(0), List.of(), List.of());
        int completed = 0;
        while (completed < 20) {
            int[] prior = stopped.state();
            stopped.runStep();
            completed++;
            if (GraphMpiEngine.converged(prior, stopped.state())) break;
        }
        check(completed == 5 && stopped.compromisedCount() == 9,
                "Distributed convergence did not include the final unchanged synchronization step");
        System.out.println("PASS: five-rank collective kernel matches the sequential ring reference each step");
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
