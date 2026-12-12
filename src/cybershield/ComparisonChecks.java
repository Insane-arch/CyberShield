package cybershield;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class ComparisonChecks {
    private ComparisonChecks() {}

    public static void main(String[] args) throws Exception {
        workloads();
        metrics();
        archivedResults();
        chartRendering();
        System.out.println("Comparison checks passed.");
    }

    private static void workloads() throws Exception {
        var chain = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 100, 99, 4);
        var shortChain = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 100, 20, 4);
        var ring = new ComparisonWorkload(CpuWorkload.Topology.RING, 100, 99, 4);
        var shortBatch = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 100, 99, 1);
        require(chain.tasks() == 12 && chain.scenarios(3).get(11).defence() == CpuWorkload.Defence.PROTECT, "Ordered twelve-task workload");
        for (var mode : ComparisonMode.values()) {
            require(mode.incompatibility(chain).isEmpty(), "Common four-repetition chain supports " + mode);
        }
        require(ComparisonMode.CUDA_GPU.incompatibility(ring).isPresent(), "CUDA requires chain topology");
        require(ComparisonMode.MPI_RANKS.incompatibility(shortBatch).isPresent(), "MPI requires four repetitions");
        require(ComparisonMode.TCP_WORKERS.incompatibility(shortChain).isPresent(), "TCP requires the fixed step count");
        require(ComparisonMode.TCP_WORKERS.incompatibility(shortBatch).isEmpty(), "TCP supports one scenario group");
        var cpu = new ComparisonCpuService();
        var reference = cpu.sequential(chain);
        for (var other : List.of(shortChain, ring, shortBatch)) {
            try {
                ComparisonCorrectness.verify(reference, cpu.sequential(other));
                throw new AssertionError("Different workloads must not compare.");
            } catch (IllegalArgumentException expected) {
                require(expected.getMessage().contains("identical"), "Incompatible comparison diagnostic");
            }
        }
    }

    private static void metrics() throws InterruptedException {
        var workload = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 3, 2, 1);
        var source = new ComparisonCpuService().sequential(workload);
        var scope = ComparisonTiming.COMPUTE;
        var reference = timed(source, ComparisonMode.SEQUENTIAL_CPU, scope, 8, 1);
        var parallel = timed(source, ComparisonMode.THREAD_POOL_CPU, scope, 2, 4);
        var checked = ComparisonCorrectness.verify(reference, parallel);
        var values = ComparisonMetrics.from(reference, parallel, checked, scope);
        require(values.speedup().orElseThrow() == 4.0 && values.efficiency().orElseThrow() == 1.0, "Matched timing ratios");
        require(ComparisonMetrics.from(reference, parallel, checked, ComparisonTiming.PROCESS).speedup().isEmpty(), "Different scope");
        var cuda = timed(source, ComparisonMode.CUDA_GPU, scope, 2, 1);
        require(ComparisonMetrics.from(reference, cuda, checked, scope).efficiency().isEmpty(), "No CUDA efficiency denominator");
        var zero = timed(source, ComparisonMode.DATA_PARALLEL_CPU, scope, 0, 2);
        require(ComparisonMetrics.from(reference, zero, checked, scope).speedup().isEmpty(), "Zero timing");
        var damaged = new ArrayList<>(parallel.tasks());
        var original = damaged.getFirst();
        damaged.set(0, new ComparisonResult.Task(original.defence(), 0, original.finalStates()));
        var corrupt = new ComparisonResult(parallel.mode(), workload, damaged,
                Map.of(scope, Duration.ofNanos(1)), 4, false);
        var mismatch = ComparisonCorrectness.verify(reference, corrupt);
        require(mismatch.mismatchedTasks().equals(List.of(1)), "First compromised count differs");
        require(ComparisonMetrics.from(reference, corrupt, mismatch, scope).speedup().isEmpty(), "Failed correctness bars performance metrics");
        var request = new ComparisonRequest(workload, java.util.Set.of(), 1, 128, null, false, null);
        var rows = List.of(new ComparisonRun.Row(reference.mode(), reference, checked, ""),
                new ComparisonRun.Row(parallel.mode(), parallel, checked, ""),
                new ComparisonRun.Row(cuda.mode(), cuda, checked, ""),
                new ComparisonRun.Row(corrupt.mode(), corrupt, mismatch, ""));
        require(ComparisonMetrics.fastest(new ComparisonRun(request, reference, rows, ""), scope)
                .equals(List.of(ComparisonMode.THREAD_POOL_CPU, ComparisonMode.CUDA_GPU)), "Verified ties preserve both winners");
        require(ComparisonTiming.fromMilliseconds(1.25).equals(Duration.ofNanos(1_250_000)), "Milliseconds to nanoseconds");
    }

    private static void chartRendering() throws Exception {
        var workload = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 3, 2, 1);
        var source = new ComparisonCpuService().sequential(workload);
        var scope = ComparisonTiming.COMPUTE;
        var reference = timed(source, source.mode(), scope, 8, 1);
        var zero = timed(source, ComparisonMode.THREAD_POOL_CPU, scope, 0, 2);
        var checked = ComparisonCorrectness.verify(reference, zero);
        var request = new ComparisonRequest(workload, java.util.Set.of(), 1, 128, null, false, null);
        var run = new ComparisonRun(request, reference,
                List.of(new ComparisonRun.Row(zero.mode(), zero, checked, "")), "");
        javax.swing.SwingUtilities.invokeAndWait(() -> {
            var timeChart = new ComparisonChart(scope, ComparisonChart.Metric.TIME);
            timeChart.update(run);
            require(hasLabel(timeChart, "0.000 ms"), "Zero timing is shown as a measurement");
            var speedupChart = new ComparisonChart(scope, ComparisonChart.Metric.SPEEDUP);
            speedupChart.update(run);
            require(hasLabel(speedupChart, "Unavailable"), "Zero timing does not produce a speedup");
        });
    }

    private static boolean hasLabel(java.awt.Container container, String text) {
        for (var child : container.getComponents()) {
            if (child instanceof javax.swing.JLabel label && text.equals(label.getText())) return true;
            if (child instanceof java.awt.Container nested && hasLabel(nested, text)) return true;
        }
        return false;
    }

    private static void archivedResults() throws java.io.IOException {
        var evidence = ProjectPaths.discover().getDocumentationDirectory().resolve("benchmarks/unified-comparison-local.csv");
        var csv = CsvReader.read(evidence);
        require(csv.size() == 28, "Three complete archived trials");
        require(csv.getFirst().equals(List.of("trial", "topology", "computers", "steps", "repetitions", "tasks", "mode", "scope",
                "elapsed_ns", "parallelism_used", "speedup", "efficiency", "correctness")), "Archive schema and timing units");
        for (int trial = 1; trial <= 3; trial++) {
            String index = Integer.toString(trial);
            var rows = csv.subList(1, csv.size()).stream().filter(row -> row.getFirst().equals(index)).toList();
            require(rows.size() == 9, "Complete timing scopes for archived trial " + trial);
            var identities = new java.util.HashSet<List<String>>();
            var baseline = new java.util.EnumMap<ComparisonTiming, Long>(ComparisonTiming.class);
            for (var row : rows) {
                if (row.get(6).equals(ComparisonMode.SEQUENTIAL_CPU.name())) {
                    baseline.put(ComparisonTiming.valueOf(row.get(7)), Long.parseLong(row.get(8)));
                }
            }
            require(baseline.keySet().equals(java.util.Set.of(ComparisonTiming.COMPUTE, ComparisonTiming.PROCESS)), "Matched baseline scopes");
            for (var row : rows) {
                require(row.subList(1, 6).equals(List.of("CHAIN", "100", "99", "4", "12")), "Same archived workload in every timing row");
                require(identities.add(row.subList(6, 8)), "Unique mode and scope per trial");
                require(ComparisonCorrectness.Level.valueOf(row.get(12)) != ComparisonCorrectness.Level.MISMATCH, "Verified archived result");
                var scope = ComparisonTiming.valueOf(row.get(7));
                long nanos = Long.parseLong(row.get(8));
                require(nanos > 0, "Recorded timing is positive");
                if (scope == ComparisonTiming.GPU_TOTAL) {
                    require(row.get(10).isBlank() && row.get(11).isBlank(), "Transfer-inclusive GPU clock stays in its own timing scope");
                } else {
                    double ratio = (double) baseline.get(scope) / nanos;
                    require(Math.abs(Double.parseDouble(row.get(10)) - ratio) < 1e-10, "Archived speedup uses the matching baseline");
                    if (row.get(6).equals(ComparisonMode.CUDA_GPU.name())) {
                        require(row.get(9).isBlank() && row.get(11).isBlank(), "CUDA efficiency remains unavailable");
                    } else {
                        int parallelism = Integer.parseInt(row.get(9));
                        require(Math.abs(Double.parseDouble(row.get(11)) - ratio / parallelism) < 1e-10, "Archived efficiency uses recorded parallelism");
                    }
                }
            }
        }
    }

    private static ComparisonResult timed(ComparisonResult source, ComparisonMode mode, ComparisonTiming scope,
                                          long nanos, int parallelism) {
        return new ComparisonResult(mode, source.workload(), source.tasks(), Map.of(scope, Duration.ofNanos(nanos)), parallelism, false);
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name);
        }
    }
}
