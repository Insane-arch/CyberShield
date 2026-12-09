package cybershieldmpi;

import java.util.List;

public final class GraphReferenceChecks {
    public static void main(String[] args) {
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
        var empty = new GraphReference(GraphTopology.random(4, 0, 1), List.of(), List.of(), List.of());
        check(empty.run(3, true) == 1 && empty.compromisedCount() == 0,
                "Empty initial state did not converge consistently");
        rejects(() -> new GraphReference(line, List.of(7), List.of(), List.of()));
        rejects(() -> new GraphReference(line, List.of(0, 0), List.of(), List.of()));
        rejects(() -> reference.run(-1, false));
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
