package cybershieldmpi;

import java.util.BitSet;
import java.util.List;
import java.util.Objects;

/** Sequential synchronous reference for arbitrary undirected graph infection. */
public final class GraphReference {
    private final GraphTopology topology;
    private final BitSet isolated;
    private final BitSet protectedNodes;
    private BitSet compromised;
    private int completedSteps;

    public GraphReference(GraphTopology topology, List<Integer> initiallyCompromised,
            List<Integer> isolatedNodes, List<Integer> protectedNodes) {
        this.topology = Objects.requireNonNull(topology, "topology");
        isolated = states(isolatedNodes);
        this.protectedNodes = states(protectedNodes);
        compromised = states(initiallyCompromised);
    }

    private BitSet states(List<Integer> vertices) {
        Objects.requireNonNull(vertices, "vertices");
        BitSet result = new BitSet(topology.nodes().size());
        for (int vertex : vertices) {
            if (vertex < 0 || vertex >= topology.nodes().size() || result.get(vertex)) {
                throw new IllegalArgumentException("State vertex is duplicated or outside the topology.");
            }
            result.set(vertex);
        }
        return result;
    }

    public int runStep() {
        BitSet next = (BitSet) compromised.clone();
        for (int source = compromised.nextSetBit(0); source >= 0; source = compromised.nextSetBit(source + 1)) {
            if (isolated.get(source)) continue;
            for (int edge = 0; edge < topology.degree(source); edge++) {
                int target = topology.neighbourAt(source, edge);
                if (!compromised.get(target) && !isolated.get(target) && !protectedNodes.get(target)) next.set(target);
            }
        }
        BitSet added = (BitSet) next.clone();
        added.andNot(compromised);
        compromised = next;
        completedSteps++;
        return added.cardinality();
    }

    public int run(int maximumSteps, boolean stopAtConvergence) {
        if (maximumSteps < 0 || maximumSteps > 1_000_000) throw new IllegalArgumentException("Invalid graph step limit.");
        int steps = 0;
        while (steps < maximumSteps) {
            int added = runStep();
            steps++;
            if (stopAtConvergence && added == 0) break;
        }
        return steps;
    }

    public int completedSteps() { return completedSteps; }

    void isolate(int vertex) {
        isolated.set(Objects.checkIndex(vertex, topology.nodes().size()));
    }

    void protect(int vertex) {
        protectedNodes.set(Objects.checkIndex(vertex, topology.nodes().size()));
    }
    public int compromisedCount() { return compromised.cardinality(); }
    public boolean compromised(int vertex) {
        if (vertex < 0 || vertex >= topology.nodes().size()) throw new IndexOutOfBoundsException(vertex);
        return compromised.get(vertex);
    }
    public int[] state() {
        int[] result = new int[topology.nodes().size()];
        for (int bit = compromised.nextSetBit(0); bit >= 0; bit = compromised.nextSetBit(bit + 1)) result[bit] = 1;
        return result;
    }
}
