package cybershieldmpi;

import java.util.Arrays;

/** Compares every supplied rank-gathered graph snapshot to the independent reference. */
public final class GraphDifferentialVerifier {
    private GraphDifferentialVerifier() {
    }

    public static void verify(GraphTopology topology, int[] initial, int[] isolated, int[] protectedNodes,
            int[][] distributedSteps) {
        if (distributedSteps == null) throw new IllegalArgumentException("Step snapshots are required.");
        var reference = new GraphReference(topology,
                java.util.stream.IntStream.range(0, initial.length).filter(index -> initial[index] == 1).boxed().toList(),
                Arrays.stream(isolated).boxed().toList(), Arrays.stream(protectedNodes).boxed().toList());
        for (int step = 0; step < distributedSteps.length; step++) {
            reference.runStep();
            if (!Arrays.equals(reference.state(), distributedSteps[step])) {
                throw new IllegalStateException("Distributed graph differs from reference after step " + (step + 1) + ".");
            }
        }
    }
}
