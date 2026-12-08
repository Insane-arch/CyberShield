package cybershield;

import java.util.List;

record CudaResultPresentation(CudaSimulationConfig configuration, List<Row> rows) {
    CudaResultPresentation {
        rows = List.copyOf(rows);
    }

    record Row(CudaSimulationResult.Scenario scenario, String label, int cpuCompromised,
               int gpuCompromised, boolean statesMatch, boolean expectedStatesMatch) {}

    static CudaResultPresentation from(CudaSimulationResult result) {
        int middle = result.configuration().middleComputer();
        return new CudaResultPresentation(result.configuration(), result.scenarios().stream()
                .map(row -> new Row(row.scenario(), row.scenario().label(middle),
                        row.cpuCompromised(), row.gpuCompromised(), row.statesMatch(),
                        row.expectedStatesMatch()))
                .toList());
    }
}
