package cybershieldmpi;

public final class GraphPartitionStateChecks {
    public static void main(String[] args) {
        var graph = GraphTopology.ring(8);
        var partition = GraphPartition.contiguous(graph, 3);
        var state = new GraphPartitionState(partition, 1, new int[] {1, 0, 0, 0, 0, 0, 0, 0});
        check(java.util.Arrays.equals(state.vertices(), new int[] {3, 4, 5}) && state.compromisedCount() == 0,
                "Local state did not initialize only owned vertices");
        state.advance(new int[] {1, 0, 0, 0, 0, 0, 0, 0});
        check(java.util.Arrays.equals(state.snapshot(), new int[] {0, 0, 0}),
                "Local state advanced without an infected adjacent vertex");
        rejects(() -> new GraphPartitionState(partition, 3, new int[8]));
        rejects(() -> new GraphPartitionState(partition, 1, new int[] {0, 0, 0, 0, 0, 0, 0, 2}));
        System.out.println("PASS: rank-local arbitrary graph state ownership and synchronous buffering");
    }

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid local state was accepted");
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
