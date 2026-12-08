package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;

public final class CpuExecutionChecks {
    private CpuExecutionChecks() {}

    public static void main(String[] args) throws Exception {
        checkCpuStates();
        checkInterruptedWorker();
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

    private static void checkInterruptedWorker() throws Exception {
        var workload = new CpuWorkload(CpuWorkload.Topology.CHAIN, 1000, 1000, CpuWorkload.Defence.NONE, 8);
        var delivered = new CompletableFuture<CpuBackgroundExecution.Completion<CpuExecutionResult>>();
        var worker = CpuBackgroundExecution.start(workload, CpuExecutionResult.Mode.POOLED, outcome -> {
            if (SwingUtilities.isEventDispatchThread()) {
                delivered.complete(outcome);
            } else {
                delivered.completeExceptionally(new AssertionError("Expected completion on the EDT."));
            }
        });
        worker.interrupt();
        var outcome = delivered.get(15, TimeUnit.SECONDS);
        worker.join(TimeUnit.SECONDS.toMillis(3));
        require(!worker.isAlive() && outcome.result() == null && outcome.failure() instanceof InterruptedException,
                "cancelled CPU worker exited and published no partial result");

        var next = new CpuExecutionService().run(new CpuWorkload(CpuWorkload.Topology.CHAIN, 7, 2,
                CpuWorkload.Defence.NONE, 2), CpuExecutionResult.Mode.POOLED);
        require(next.compromisedCount() == 3, "pooled execution recovers after interruption");
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
