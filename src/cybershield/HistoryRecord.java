package cybershield;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

record HistoryRecord(UUID id, Instant completedAt, String workspace, String execution, RecordedSimulation simulation, RecordedBenchmark benchmark) {
    enum Kind { SIMULATION, BENCHMARK, COMPARISON }

    HistoryRecord {
        Objects.requireNonNull(id);
        Objects.requireNonNull(completedAt);
        if (workspace == null || workspace.isBlank() || execution == null || execution.isBlank()
                || (simulation == null) == (benchmark == null)) {
            throw new IllegalArgumentException("History requires execution metadata and exactly one result.");
        }
    }

    static HistoryRecord completed(Clock clock, String workspace, String execution,
                                   RecordedSimulation simulation, RecordedBenchmark benchmark) {
        return new HistoryRecord(UUID.randomUUID(), clock.instant(), workspace, execution, simulation, benchmark);
    }

    Kind kind() {
        if (simulation != null) {
            return Kind.SIMULATION;
        }
        return benchmark.comparison() ? Kind.COMPARISON : Kind.BENCHMARK;
    }

    int resultRows() {
        return simulation != null ? simulation.rows().size() : benchmark.rows().size();
    }
}
