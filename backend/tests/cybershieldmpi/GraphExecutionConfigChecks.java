package cybershieldmpi;

public final class GraphExecutionConfigChecks {
    public static void main(String[] args) {
        var topology = GraphTopology.grid(4, 5);
        var partition = GraphPartition.roundRobin(topology, 3);
        int[] initial = new int[20]; initial[0] = 1;
        var config = new GraphExecutionConfig(topology, partition, initial, new int[] {4}, new int[] {8});
        int[] wire = config.encode();
        var decoded = GraphExecutionConfig.decode(topology, wire);
        check(decoded.partition().ranks() == 3 && decoded.initialState()[0] == 1
                && decoded.isolated()[0] == 4 && decoded.protectedNodes()[0] == 8,
                "Encoded graph configuration failed round trip");
        wire[0] = 0;
        check(GraphExecutionConfig.decode(topology, config.encode()).initialState()[0] == 1,
                "Wire payload mutation changed the source configuration");
        rejects(() -> GraphExecutionConfig.decode(topology, new int[] {0, 20, 31, 3, 0, 0}));
        int[] truncated = config.encode();
        rejects(() -> GraphExecutionConfig.decode(topology, java.util.Arrays.copyOf(truncated, truncated.length - 1)));
        rejects(() -> new GraphExecutionConfig(topology, partition, initial, new int[] {4, 4}, new int[0]));
        var plan = new GraphCommunicationPlan(partition);
        check(plan.peers(0).stream().map(GraphCommunicationPlan.Peer::rank).toList().equals(java.util.List.of(1, 2))
                && plan.peers(0).stream().mapToInt(peer -> peer.sendVertices().size()).sum() > 0
                && plan.peers(0).stream().allMatch(peer -> peer.sendVertices().stream()
                        .allMatch(vertex -> partition.ownerOf(vertex) == 0))
                && plan.crossPartitionEdgeCount() == partition.crossPartitionEdges().size()
                && plan.totalSendVertexReferences() <= plan.crossPartitionEdgeCount() * 2L,
                "Arbitrary graph communication plan omitted a cross-partition boundary");
        var star = GraphTopology.star(20);
        var aggregate = new GraphCommunicationPlan(GraphPartition.contiguous(star, 2));
        var first = aggregate.peers(0).getFirst();
        var second = aggregate.peers(1).getFirst();
        check(aggregate.crossPartitionEdgeCount() == 10 && aggregate.totalSendVertexReferences() == 11
                && first.sendVertices().equals(java.util.List.of(0))
                && first.receiveVertices().equals(second.sendVertices())
                && second.receiveVertices().equals(first.sendVertices()),
                "Peer aggregation did not deduplicate the hub or preserve reciprocal ordering");
        System.out.println("PASS: bounded graph configuration encoding and rank payload validation");
    }
    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid MPI graph payload was accepted");
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
