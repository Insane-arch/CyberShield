package cybershield;

import java.util.ArrayList;
import java.util.List;

public final class CpuExecutionChecks {
    private CpuExecutionChecks() {}

    public static void main(String[] args) throws Exception {
        checkCpuStates();
        System.out.println("CPU execution checks passed.");
    }

    private static void checkCpuStates() throws Exception {
        var service = new CpuExecutionService();
        for (var topology : CpuWorkload.Topology.values()) {
            for (var defence : CpuWorkload.Defence.values()) {
                for (int steps : List.of(0, 6)) {
                    var workload = new CpuWorkload(topology, 11, steps, defence, 3);
                    var network = workload.createNetwork();
                    var reference = new SequentialSimulator(network);
                    var counts = new ArrayList<Integer>();
                    counts.add(reference.getCompromisedCount());
                    for (int step = 0; step < steps; step++) {
                        reference.runStep();
                        counts.add(reference.getCompromisedCount());
                    }
                    for (var mode : CpuExecutionResult.Mode.values()) {
                        var result = service.run(workload, mode);
                        require(result.history().stream().map(SimulationHistory.HistoryEntry::totalCompromised)
                                .toList().equals(counts), "per-step counts");
                        require(result.states().equals(CpuExecutionService.snapshot(network)), "final state and defences");
                    }
                }
            }
        }
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
