package cybershield;

import java.util.ArrayList;

final class CpuExecutionService {
    CpuExecutionResult run(CpuWorkload workload, CpuExecutionResult.Mode mode) throws InterruptedException {
        var network = workload.createNetwork();
        var history = new ArrayList<SimulationHistory.HistoryEntry>(workload.steps() + 1);
        long elapsed = 0;
        try (var execution = open(network, workload, mode)) {
            int total = execution.getCompromisedCount();
            history.add(new SimulationHistory.HistoryEntry(0, 0, total, workload.computers() - total));
            for (int step = 1; step <= workload.steps(); step++) {
                if (Thread.currentThread().isInterrupted()) {
                    throw new InterruptedException("CPU execution interrupted.");
                }
                long start = System.nanoTime();
                int newly = execution.runStep();
                elapsed += System.nanoTime() - start;
                total += newly;
                history.add(new SimulationHistory.HistoryEntry(step, newly, total, workload.computers() - total));
            }
        }

        return new CpuExecutionResult(workload, mode, elapsed, history, snapshot(network));
    }

    static java.util.List<CpuExecutionResult.NodeState> snapshot(Network network) {
        var states = new ArrayList<CpuExecutionResult.NodeState>(network.getSize());
        for (int id = 1; id <= network.getSize(); id++) {
            var computer = network.getComputer(id);
            states.add(new CpuExecutionResult.NodeState(id, computer.isCompromised(),
                    computer.isIsolated(), computer.isProtected()));
        }
        return java.util.List.copyOf(states);
    }

    private static CpuStepExecution open(Network network, CpuWorkload workload, CpuExecutionResult.Mode mode) {
        return switch (mode) {
            case SEQUENTIAL -> CpuStepExecution.sequential(network);
            case PER_STEP -> CpuStepExecution.perStep(network, workload.workers());
            case POOLED -> CpuStepExecution.pooled(network, workload.workers());
        };
    }
}
