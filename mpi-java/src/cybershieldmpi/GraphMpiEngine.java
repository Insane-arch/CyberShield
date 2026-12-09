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
        local.advance(exchanged);
        int[] vertices = local.vertices();
        int[] result = new int[config.topology().nodes().size()];
        int[] state = local.snapshot();
        for (int index = 0; index < vertices.length; index++) result[vertices[index]] = state[index];
        return result;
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
}
