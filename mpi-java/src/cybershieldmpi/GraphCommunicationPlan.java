package cybershieldmpi;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Per-rank arbitrary-graph cross-partition vertex exchange schedule. */
public final class GraphCommunicationPlan {
    public record Peer(int rank, List<Integer> sendVertices, List<Integer> receiveVertices) {
        public Peer {
            sendVertices = List.copyOf(sendVertices);
            receiveVertices = List.copyOf(receiveVertices);
        }
    }

    private final List<List<Peer>> peers;
    private final int crossPartitionEdgeCount;
    private final long totalSendVertexReferences;

    public GraphCommunicationPlan(GraphPartition partition) {
        if (partition == null) throw new IllegalArgumentException("A graph partition is required.");
        var mutable = new java.util.ArrayList<Map<Integer, int[][]>>();
        int crossEdges = 0;
        for (int rank = 0; rank < partition.ranks(); rank++) mutable.add(new TreeMap<>());
        for (int edgeIndex = 0; edgeIndex < partition.topology().edges().size(); edgeIndex++) {
            var edge = partition.topology().edges().get(edgeIndex);
            int first = partition.topology().indexOf(edge.sourceNodeId());
            int second = partition.topology().indexOf(edge.targetNodeId());
            int firstRank = partition.ownerOf(first);
            int secondRank = partition.ownerOf(second);
            if (firstRank == secondRank) continue;
            crossEdges++;
            mutable.get(firstRank).computeIfAbsent(secondRank, ignored -> new int[][] {new int[0], new int[0]});
            mutable.get(secondRank).computeIfAbsent(firstRank, ignored -> new int[][] {new int[0], new int[0]});
            mutable.get(firstRank).get(secondRank)[0] = append(mutable.get(firstRank).get(secondRank)[0], first);
            mutable.get(firstRank).get(secondRank)[1] = append(mutable.get(firstRank).get(secondRank)[1], second);
            mutable.get(secondRank).get(firstRank)[0] = append(mutable.get(secondRank).get(firstRank)[0], second);
            mutable.get(secondRank).get(firstRank)[1] = append(mutable.get(secondRank).get(firstRank)[1], first);
        }
        var built = new java.util.ArrayList<List<Peer>>();
        for (var rank : mutable) {
            built.add(rank.entrySet().stream().map(entry -> new Peer(entry.getKey(),
                    java.util.Arrays.stream(entry.getValue()[0]).boxed().toList(),
                    java.util.Arrays.stream(entry.getValue()[1]).boxed().toList())).toList());
        }
        peers = List.copyOf(built);
        crossPartitionEdgeCount = crossEdges;
        totalSendVertexReferences = peers.stream().flatMap(List::stream)
                .mapToLong(peer -> peer.sendVertices().size()).sum();
    }

    private static int[] append(int[] values, int value) {
        int[] result = java.util.Arrays.copyOf(values, values.length + 1);
        result[values.length] = value;
        return result;
    }

    public List<Peer> peers(int rank) {
        return peers.get(java.util.Objects.checkIndex(rank, peers.size()));
    }

    public int crossPartitionEdgeCount() { return crossPartitionEdgeCount; }

    public long totalSendVertexReferences() { return totalSendVertexReferences; }
}
