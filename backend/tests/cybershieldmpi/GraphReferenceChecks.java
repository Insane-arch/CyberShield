package cybershieldmpi;

import java.util.List;

public final class GraphReferenceChecks {
    public static void main(String[] args) {
        var singleton = GraphTopology.tree(1, 0, 1);
        var root = new GraphReference(singleton, List.of(0), List.of(), List.of());
        check(root.run(3, true) == 1 && root.compromisedCount() == 1 && singleton.degree(0) == 0,
                "Single-vertex topology did not converge with its initial state.");
        var line = GraphTopology.ring(7);
        var reference = new GraphReference(line, List.of(0), List.of(), List.of());
        check(reference.runStep() == 2 && reference.runStep() == 2 && reference.compromisedCount() == 5,
                "Synchronous ring propagation advanced by an unexpected distance");
        check(reference.run(10, true) == 2 && reference.compromisedCount() == 7,
                "Converged graph did not stop after the unchanged terminal step");
        var defended = new GraphReference(GraphTopology.ring(5), List.of(0), List.of(2), List.of(1));
        defended.run(8, false);
        check(java.util.Arrays.equals(defended.state(), new int[] {1, 0, 0, 1, 1}),
                "Isolation and protection allowed propagation through defended nodes");
        var disconnected = new GraphTopology(
                List.of(new GraphTopology.Node("a"), new GraphTopology.Node("b"),
                        new GraphTopology.Node("c"), new GraphTopology.Node("d")),
                List.of(new GraphTopology.Edge("ab", "a", "b"), new GraphTopology.Edge("cd", "c", "d")));
        var component = new GraphReference(disconnected, List.of(0), List.of(), List.of());
        check(component.run(5, true) == 2 && java.util.Arrays.equals(component.state(), new int[] {1, 1, 0, 0}),
                "Propagation crossed disconnected components.");
        var empty = new GraphReference(GraphTopology.random(4, 0, 1), List.of(), List.of(), List.of());
        check(empty.run(3, true) == 1 && empty.compromisedCount() == 0,
                "Empty initial state did not converge consistently");
        rejects(() -> new GraphReference(line, List.of(7), List.of(), List.of()));
        rejects(() -> new GraphReference(line, List.of(0, 0), List.of(), List.of()));
        rejects(() -> reference.run(-1, false));
        var verifierTopology = GraphTopology.grid(3, 4);
        var verifier = new GraphReference(verifierTopology, List.of(0), List.of(4), List.of(7));
        int[][] snapshots = new int[5][];
        for (int step = 0; step < snapshots.length; step++) {
            verifier.runStep(); snapshots[step] = verifier.state();
        }
        int[] initial = new int[12]; initial[0] = 1;
        GraphDifferentialVerifier.verify(verifierTopology, initial, new int[] {4}, new int[] {7}, snapshots);
        snapshots[2][0] ^= 1;
        try {
            GraphDifferentialVerifier.verify(verifierTopology, initial, new int[] {4}, new int[] {7}, snapshots);
            throw new AssertionError("Transient graph state mismatch was not detected");
        } catch (IllegalStateException expected) {
            check(expected.getMessage().contains("step 3"), "Differential verifier identified wrong step");
        }
        System.out.println("PASS: arbitrary graph synchronous reference, defences and convergence");
    }
    private static void rejects(Runnable test) {
        try { test.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError("Invalid reference configuration was accepted");
    }
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }
}
