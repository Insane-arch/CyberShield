package cybershield;

record HistoryRecord(String workspace, String execution, RecordedSimulation simulation, RecordedBenchmark benchmark) {
    enum Kind { SIMULATION, BENCHMARK, COMPARISON }

    HistoryRecord {
        if (workspace == null || workspace.isBlank() || execution == null || execution.isBlank()
                || (simulation == null) == (benchmark == null)) {
            throw new IllegalArgumentException("History requires execution metadata and exactly one result.");
        }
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
