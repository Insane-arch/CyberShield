package cybershield;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

/** Rankings compare configurations with the same chain and propagation budget. */
record CudaBlockTimingComparison(Chain chain, List<CudaBenchmarkSummary> rankedByGpuTotal) {
    record Chain(int computers, int steps) {}

    CudaBlockTimingComparison {
        rankedByGpuTotal = List.copyOf(rankedByGpuTotal);
        if (rankedByGpuTotal.isEmpty()) {
            throw new IllegalArgumentException("A timing comparison requires measured configurations.");
        }
    }

    List<Integer> fastestGpuTotalBlocks() {
        double best = rankedByGpuTotal.get(0).gpuTotal().median();
        return rankedByGpuTotal.stream().filter(summary -> Double.compare(summary.gpuTotal().median(), best) == 0)
                .map(summary -> summary.workload().blockSize()).toList();
    }

    List<Integer> fastestGpuPropagationBlocks() {
        double best = rankedByGpuTotal.stream().mapToDouble(summary -> summary.gpuSpread().median()).min().orElseThrow();
        return rankedByGpuTotal.stream().filter(summary -> Double.compare(summary.gpuSpread().median(), best) == 0)
                .map(summary -> summary.workload().blockSize()).sorted().toList();
    }

    static List<CudaBlockTimingComparison> group(List<CudaBenchmarkSummary> summaries) {
        var groups = new LinkedHashMap<Chain, List<CudaBenchmarkSummary>>();
        for (var summary : summaries) {
            var workload = summary.workload();
            groups.computeIfAbsent(new Chain(workload.computers(), workload.steps()), key -> new ArrayList<>())
                    .add(summary);
        }

        var comparisons = new ArrayList<CudaBlockTimingComparison>();
        var order = Comparator.comparingDouble((CudaBenchmarkSummary summary) -> summary.gpuTotal().median())
                .thenComparingInt(summary -> summary.workload().blockSize());
        groups.forEach((chain, group) -> {
            group.sort(order);
            comparisons.add(new CudaBlockTimingComparison(chain, group));
        });
        return List.copyOf(comparisons);
    }
}
