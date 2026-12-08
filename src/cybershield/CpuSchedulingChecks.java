package cybershield;

import java.util.ArrayList;
import java.util.List;

public final class CpuSchedulingChecks {
    private CpuSchedulingChecks() {}

    public static void main(String[] args) throws Exception {
        var workloads = new ArrayList<CpuWorkload>();
        for (var topology : CpuWorkload.Topology.values()) {
            for (var defence : CpuWorkload.Defence.values()) {
                workloads.add(new CpuWorkload(topology, 13 + workloads.size(),
                        workloads.size(), defence, 3));
            }
        }
        var reference = new ArrayList<CpuBatchExecutionService.ScenarioResult>();
        for (var workload : workloads) {
            var result = new CpuExecutionService().run(workload, CpuExecutionResult.Mode.SEQUENTIAL);
            reference.add(new CpuBatchExecutionService.ScenarioResult(workload, result.compromisedCount(),
                    result.states()));
        }

        var service = new CpuBatchExecutionService();
        for (var schedule : CpuBatchExecutionService.Schedule.values()) {
            for (int workers : List.of(1, 3)) {
                var measured = service.run(workloads, schedule, workers);
                if (!measured.scenarios().equals(reference)) {
                    throw new AssertionError("Scenario state mismatch for " + schedule + ", workers " + workers);
                }
            }
        }
        System.out.println("CPU scheduling checks passed for five schedules, two worker counts and nine scenarios.");
    }
}
