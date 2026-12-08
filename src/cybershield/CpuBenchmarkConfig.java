package cybershield;

import java.util.HashSet;
import java.util.List;

record CpuBenchmarkConfig(List<Integer> workerCounts, int warmups, int trials) {
    static final int MAX_WARMUPS = 20;
    static final int MAX_TRIALS = 100;

    CpuBenchmarkConfig {
        workerCounts = List.copyOf(workerCounts);
        if (workerCounts.isEmpty() || new HashSet<>(workerCounts).size() != workerCounts.size()) {
            throw new IllegalArgumentException("Choose a nonempty list of unique benchmark worker counts.");
        }
        int maximum = CpuWorkload.maximumWorkers(CpuWorkload.MAX_COMPUTERS);
        if (workerCounts.stream().anyMatch(count -> count < 1 || count > maximum)) {
            throw new IllegalArgumentException("Benchmark worker counts must be between 1 and " + maximum + ".");
        }
        if (warmups < 0 || warmups > MAX_WARMUPS || trials < 1 || trials > MAX_TRIALS) {
            throw new IllegalArgumentException("Enter 0–20 CPU warm-ups and 1–100 measured trials.");
        }
    }
}
