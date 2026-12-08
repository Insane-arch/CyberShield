package cybershield;

import java.util.List;
import java.util.Objects;

record CpuExecutionResult(CpuWorkload workload, Mode mode, long elapsedNanos,
                          List<SimulationHistory.HistoryEntry> history, List<NodeState> states) {
    enum Mode {
        SEQUENTIAL("Sequential"),
        PER_STEP("Per-step data parallel"),
        POOLED("Pooled data parallel");

        private final String label;

        Mode(String label) {
            this.label = label;
        }

        @Override public String toString() {
            return label;
        }
    }

    record NodeState(int id, boolean compromised, boolean isolated, boolean protectedNode) {}

    CpuExecutionResult {
        Objects.requireNonNull(workload);
        Objects.requireNonNull(mode);
        history = List.copyOf(history);
        states = List.copyOf(states);
        if (elapsedNanos < 0 || history.size() != workload.steps() + 1 || states.size() != workload.computers()) {
            throw new IllegalArgumentException("Execution result does not match its workload.");
        }
    }

    int compromisedCount() {
        return history.get(history.size() - 1).totalCompromised();
    }
}
