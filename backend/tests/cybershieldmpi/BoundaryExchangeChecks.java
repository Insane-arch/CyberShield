package cybershieldmpi;

public final class BoundaryExchangeChecks {
    public static void main(String[] args) {
        if (BoundaryExchange.validateBoundaryState(4, 4, 0) != 0
                || BoundaryExchange.validateBoundaryState(4, 4, 1) != 1) {
            throw new AssertionError("Valid boundary state changed.");
        }
        rejects(4, 3, 1, "expected 4, received 3");
        rejects(4, 5, 1, "expected 4, received 5");
        rejects(4, 4, -1, "Invalid boundary state at step 4: -1");
        rejects(4, 4, 2, "Invalid boundary state at step 4: 2");
        System.out.println("PASS: Boundary validation rejected stale, future and invalid state values.");
    }

    private static void rejects(int step, int received, int state, String message) {
        try {
            BoundaryExchange.validateBoundaryState(step, received, state);
            throw new AssertionError("Accepted an invalid boundary observation.");
        } catch (IllegalStateException expected) {
            if (!expected.getMessage().contains(message)) {
                throw new AssertionError("Wrong boundary failure diagnostic", expected);
            }
        }
    }
}
