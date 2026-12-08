package cybershield;

import java.util.ArrayList;
import java.util.List;

record ComparisonCorrectness(Level level, List<Integer> mismatchedTasks) {
    enum Level {
        FINAL_STATES("Final states verified"),
        ENGINE_STATES("Engine states and reference counts verified"),
        COUNTS("Reference counts verified"),
        MISMATCH("Mismatch");

        private final String label;

        Level(String label) {
            this.label = label;
        }

        @Override public String toString() {
            return label;
        }
    }

    ComparisonCorrectness {
        mismatchedTasks = List.copyOf(mismatchedTasks);
    }

    boolean verified() {
        return level != Level.MISMATCH;
    }

    static ComparisonCorrectness verify(ComparisonResult reference, ComparisonResult candidate) {
        if (!reference.workload().equals(candidate.workload())) {
            throw new IllegalArgumentException("Correctness requires an identical reference workload.");
        }
        var mismatches = new ArrayList<Integer>();
        boolean allStates = true;
        for (int index = 0; index < reference.tasks().size(); index++) {
            var expected = reference.tasks().get(index);
            var actual = candidate.tasks().get(index);
            boolean hasStates = !actual.finalStates().isEmpty() && !expected.finalStates().isEmpty();
            if (expected.compromised() != actual.compromised()
                    || (hasStates && !expected.finalStates().equals(actual.finalStates()))) {
                mismatches.add(index + 1);
            }
            allStates &= hasStates;
        }
        if (!mismatches.isEmpty()) {
            return new ComparisonCorrectness(Level.MISMATCH, mismatches);
        }
        Level level = allStates ? Level.FINAL_STATES : candidate.engineStatesVerified() ? Level.ENGINE_STATES : Level.COUNTS;
        return new ComparisonCorrectness(level, List.of());
    }
}
