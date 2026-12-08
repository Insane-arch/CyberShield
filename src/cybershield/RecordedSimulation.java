package cybershield;

import java.util.List;

record RecordedSimulation(List<Row> rows) {
    record Row(String scenario, Integer step, int computers, Integer newlyCompromised, int compromised,
               String verification) {
        Row {
            if (scenario == null || scenario.isBlank() || computers < 1 || compromised < 0 || compromised > computers
                    || (step != null && step < 0)
                    || (newlyCompromised != null && (newlyCompromised < 0 || newlyCompromised > compromised))
                    || verification == null) {
                throw new IllegalArgumentException("Invalid simulation history row.");
            }
        }
    }

    RecordedSimulation {
        rows = List.copyOf(rows);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("A recorded simulation must contain results.");
        }
    }

    static RecordedSimulation from(CpuExecutionResult result) {
        return new RecordedSimulation(result.history().stream()
                .map(step -> new Row(result.workload().defence().toString(), step.step(), result.workload().computers(),
                        step.newlyCompromised(), step.totalCompromised(), "Completed"))
                .toList());
    }
}
