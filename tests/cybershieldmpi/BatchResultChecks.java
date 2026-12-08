package cybershieldmpi;

import java.util.Arrays;

public final class BatchResultChecks {
    private static void expectInvalid(int[] gathered, String diagnostic) {
        try {
            BatchSimulation.orderResults(gathered, new int[] {0, 1});
        } catch (IllegalStateException expected) {
            if (expected.getMessage().startsWith(diagnostic)) {
                return;
            }
            throw expected;
        }
        throw new AssertionError("Accepted batch with expected diagnostic: " + diagnostic);
    }

    public static void main(String[] args) {
        int[] totals = BatchSimulation.orderResults(new int[] {0, 8, 2, 4, 1, 1}, new int[] {0, 2, 1});
        if (!Arrays.equals(totals, new int[] {8, 1, 4})) {
            throw new AssertionError("Batch totals should remain in workload order.");
        }
        expectInvalid(new int[] {0, 8}, "Incomplete gathered result buffer");
        expectInvalid(new int[] {0, 8, -1, -1}, "Missing result");
        expectInvalid(new int[] {0, 8, 0, 8}, "Duplicate result");
        expectInvalid(new int[] {0, 8, 2, 4}, "Out-of-range task ID");
        expectInvalid(new int[] {1, 1, 0, 8}, "Unexpected task");
        System.out.println("PASS: MPI batch result ordering and invalid IDs");
    }
}
