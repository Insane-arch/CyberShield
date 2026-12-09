package cybershieldmpi;

import java.util.Arrays;

/** MPI collective graph propagation kernel. All ranks hold validated immutable topology metadata. */
public final class GraphMpiEngine {
    private GraphMpiEngine() {
    }

    public static int[] advance(GraphExecutionConfig config, int rank, int[] exchanged) {
        if (config == null || rank < 0 || rank >= config.partition().ranks()
                || exchanged == null || exchanged.length != config.topology().nodes().size()) {
            throw new IllegalArgumentException("MPI graph step does not match the collective configuration.");
        }
        var local = new GraphPartitionState(config.partition(), rank, exchanged);
        int[] defended = exchanged.clone();
        int[] isolated = config.isolated();
        int[] protectedNodes = config.protectedNodes();
        for (int vertex : isolated) defended[vertex] = 0;
        boolean[] protectedSet = new boolean[defended.length];
        for (int vertex : protectedNodes) protectedSet[vertex] = true;
        int[] vertices = local.vertices();
        int[] before = local.snapshot();
        local.advance(defended);
        int[] result = new int[config.topology().nodes().size()];
        int[] state = local.snapshot();
        for (int index = 0; index < vertices.length; index++) {
            int vertex = vertices[index];
            result[vertex] = isolatedContains(isolated, vertex) || protectedSet[vertex]
                    ? before[index] : state[index];
        }
        return result;
    }

    private static boolean isolatedContains(int[] isolated, int vertex) {
        for (int value : isolated) if (value == vertex) return true;
        return false;
    }

    public static int changedCount(int[] before, int[] after) {
        if (before == null || after == null || before.length != after.length) {
            throw new IllegalArgumentException("Cannot compare graph states with different lengths.");
        }
        int changed = 0;
        for (int vertex = 0; vertex < before.length; vertex++) {
            if ((before[vertex] != 0 && before[vertex] != 1) || (after[vertex] != 0 && after[vertex] != 1)) {
                throw new IllegalArgumentException("Graph state must be binary.");
            }
            if (before[vertex] != after[vertex]) changed++;
        }
        return changed;
    }

    public static boolean converged(int[] previous, int[] current) {
        return changedCount(previous, current) == 0;
    }
}
