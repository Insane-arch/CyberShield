package cybershieldmpi;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;

/** Per-rank arbitrary-graph cross-partition vertex exchange schedule. */
public final class GraphCommunicationPlan {
    public record Peer(int rank, List<Integer> sendVertices, List<Integer> receiveVertices) {
        public Peer {
            sendVertices = List.copyOf(sendVertices);
            receiveVertices = List.copyOf(receiveVertices);
        }
    }

    private record Boundary(TreeSet<Integer> outgoing, TreeSet<Integer> incoming) {
        Boundary() {
            this(new TreeSet<>(), new TreeSet<>());
        }
    }

    private final List<List<Peer>> peers;
    private final int crossPartitionEdgeCount;
    private final long totalSendVertexReferences;

    public GraphCommunicationPlan(GraphPartition partition) {
        if (partition == null) throw new IllegalArgumentException("A graph partition is required.");
        var mutable = new java.util.ArrayList<Map<Integer, Boundary>>();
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
            var forward = mutable.get(firstRank).computeIfAbsent(secondRank, ignored -> new Boundary());
            var reverse = mutable.get(secondRank).computeIfAbsent(firstRank, ignored -> new Boundary());
            forward.outgoing().add(first);
            forward.incoming().add(second);
            reverse.outgoing().add(second);
            reverse.incoming().add(first);
        }
        var built = new java.util.ArrayList<List<Peer>>();
        for (var rank : mutable) {
            built.add(rank.entrySet().stream().map(entry -> new Peer(entry.getKey(),
                    List.copyOf(entry.getValue().outgoing()), List.copyOf(entry.getValue().incoming()))).toList());
        }
        peers = List.copyOf(built);
        crossPartitionEdgeCount = crossEdges;
        totalSendVertexReferences = peers.stream().flatMap(List::stream)
                .mapToLong(peer -> peer.sendVertices().size()).sum();
    }

    public List<Peer> peers(int rank) {
        return peers.get(java.util.Objects.checkIndex(rank, peers.size()));
    }

    public int crossPartitionEdgeCount() { return crossPartitionEdgeCount; }

    public long totalSendVertexReferences() { return totalSendVertexReferences; }
}
