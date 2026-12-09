package cybershieldmpi;

public final class ChainPartitionChecks {
    public static void main(String[] args) {
        for (int computers = 3; computers <= 1000; computers++) {
            for (int ranks = 1; ranks <= 12; ranks++) {
                var graph = new ChainPartition(computers, ranks);
                int nextComputer = 1;
                int edges = 0;
                for (int rank = 0; rank < ranks; rank++) {
                    var part = graph.partition(rank);
                    int expectedSize = computers / ranks + (rank < computers % ranks ? 1 : 0);
                    check(part.size() == expectedSize && part.firstComputer() == nextComputer, "Wrong partition interval");
                    check(part.equals(graph.partition(rank)), "Partition ownership changed between identical calls");
                    for (int index = 0; index < part.size(); index++) {
                        int id = part.computerId(index);
                        check(id == nextComputer++ && part.localIndex(id) == index && graph.ownerOf(id) == rank,
                                "Wrong chain ownership or index");
                    }
                    var boundaryIds = new java.util.HashSet<Integer>();
                    for (var edge : part.boundaries()) {
                        check(Math.abs(edge.localComputer() - edge.remoteComputer()) == 1
                                && graph.ownerOf(edge.localComputer()) == rank
                                && graph.ownerOf(edge.remoteComputer()) == edge.remoteRank()
                                && edge.remoteRank() != rank && boundaryIds.add(edge.remoteComputer()), "Invalid cross-rank edge");
                        check(graph.partition(edge.remoteRank()).boundaries().contains(
                                new ChainPartition.Boundary(edge.remoteComputer(), edge.localComputer(), rank)),
                                "Cross-rank edge must be represented at both endpoints");
                        edges++;
                    }
                }
                check(nextComputer == computers + 1 && edges == 2 * (Math.min(computers, ranks) - 1),
                        "Chain has missing ownership or boundary entries");
            }
        }
        var graph = new ChainPartition(3, 5);
        rejects(() -> new ChainPartition(2, 1));
        rejects(() -> new ChainPartition(1001, 1));
        rejects(() -> new ChainPartition(3, 0));
        rejects(() -> new ChainPartition(3, 13));
        rejects(() -> graph.partition(-1));
        rejects(() -> graph.partition(5));
        rejects(() -> graph.ownerOf(0));
        rejects(() -> graph.ownerOf(4));
        rejects(() -> graph.partition(0).localIndex(2));
        rejects(() -> graph.partition(0).computerId(-1));
        rejects(() -> graph.partition(4).computerId(0));
        System.out.println("PASS: All 11,976 supported chain layouts and partition boundary checks");
    }

    private static void rejects(Runnable invalid) {
        try {
            invalid.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Partition accepted an out-of-range argument");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
