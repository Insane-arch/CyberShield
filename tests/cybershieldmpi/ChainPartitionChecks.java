package cybershieldmpi;

public final class ChainPartitionChecks {
    public static void main(String[] args) {
        for (int computers : new int[] {3, 4, 8, 11, 1000}) {
            for (int ranks = 1; ranks <= 12; ranks++) {
                var graph = new ChainPartition(computers, ranks);
                int nextComputer = 1;
                int edges = 0;
                for (int rank = 0; rank < ranks; rank++) {
                    var part = graph.partition(rank);
                    int expectedSize = computers / ranks + (rank < computers % ranks ? 1 : 0);
                    check(part.size() == expectedSize, "Wrong partition size");
                    for (int index = 0; index < part.size(); index++) {
                        int id = part.computerId(index);
                        check(id == nextComputer++ && part.localIndex(id) == index && graph.ownerOf(id) == rank,
                                "Wrong chain ownership or index");
                    }
                    for (var edge : part.boundaries()) {
                        check(Math.abs(edge.localComputer() - edge.remoteComputer()) == 1
                                && graph.ownerOf(edge.localComputer()) == rank
                                && graph.ownerOf(edge.remoteComputer()) == edge.remoteRank()
                                && edge.remoteRank() != rank, "Invalid cross-rank edge");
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
        System.out.println("PASS: Balanced chain ownership, ID translation and boundary edges");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
