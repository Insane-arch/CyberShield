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

    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException | IndexOutOfBoundsException expected) { return; }
        throw new AssertionError("Invalid partition input was accepted");
    }

    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
