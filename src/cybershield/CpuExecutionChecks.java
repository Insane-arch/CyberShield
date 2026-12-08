package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;

public final class CpuExecutionChecks {
    private CpuExecutionChecks() {}

    public static void main(String[] args) throws Exception {
        checkCpuStates();
        checkInterruptedWorker();
        checkBenchmarkMetrics();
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

    private static void checkBenchmarkMetrics() throws Exception {
        var workload = new CpuWorkload(CpuWorkload.Topology.CHAIN, 17, 6, CpuWorkload.Defence.NONE, 3);
        var plan = new CpuBenchmarkPlan(workload, new CpuBenchmarkConfig(List.of(1, 3), 1, 2));
        var result = new CpuBenchmarkService().run(plan);
        require(result.rows().stream().allMatch(row -> row.medianNanos() > 0
                && row.series().elapsedNanos().size() == 2 && row.speedup().isPresent()), "measured CPU benchmark");
        var zero = new CpuBenchmarkResult(plan, List.of(
                new CpuTimingSeries(CpuTimingSeries.Kind.STEP, "Sequential", 1, List.of(0L, 0L)),
                new CpuTimingSeries(CpuTimingSeries.Kind.STEP, "Pooled data parallel", 3, List.of(0L, 0L))));
        require(zero.rows().stream().allMatch(row -> row.speedup().isEmpty() && row.efficiencyPercent().isEmpty()),
                "zero-time inputs keep speedup and efficiency unavailable");

        var archived = CsvReader.read(Path.of("docs/benchmarks/cpu-parallelism-local.csv"));
        require(archived.size() == 61 && archived.stream().allMatch(row -> row.size() == 13),
                "archived benchmark includes 60 trials and complete metrics");
        require(archived.stream().skip(1).map(row -> row.get(0)).distinct().count() == 2,
                "archive records both measurement families");
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
