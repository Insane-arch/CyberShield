package cybershieldmpi;

import cybershield.NetworkFactory;

public final class SequentialStepReferenceChecks {
    public static void main(String[] args) {
        var reference = new SequentialStepReference(5, NetworkFactory.NO_DEFENCE);
        check(reference.firstMismatch(new int[] {1, 0, 0, 0, 0}) == 0, "Wrong initial state");
        reference.advanceTo(1);
        check(reference.firstMismatch(new int[] {1, 1, 0, 0, 0}) == 0, "Wrong first step");
        check(reference.firstMismatch(new int[] {1, 0, 0, 0, 0}) == 2, "Lost intermediate mismatch");
        reference.advanceTo(4);
        check(reference.compromisedCount() == 5, "Wrong final state");
        var protectedChain = new SequentialStepReference(5, NetworkFactory.PROTECTION);
        protectedChain.advanceTo(4);
        check(protectedChain.firstMismatch(new int[] {1, 1, 0, 0, 0}) == 0, "Wrong protected state");
        System.out.println("PASS: Independent reference verified initial, intermediate and final states.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
