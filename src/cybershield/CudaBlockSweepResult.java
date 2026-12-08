package cybershield;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.ToDoubleFunction;
import java.util.Objects;

/** Completed sweeps contain exactly one ordered group of measured trials per planned case. */
record CudaBlockSweepResult(CudaBlockSweepPlan plan, List<CudaBenchmarkTrial> measuredTrials) {
    record LaunchGeometry(int configurationId, CudaSimulationConfig workload, int blocks,
                          int configuredThreads, int activeThreads, int unusedThreads) {}

    List<LaunchGeometry> launchGeometries() {
        var launches = new ArrayList<LaunchGeometry>(plan.workloads().size());
        for (int index = 0; index < plan.workloads().size(); index++) {
            var workload = plan.workloads().get(index);
            launches.add(new LaunchGeometry(index + 1, workload, workload.gpuBlocks(),
                    workload.configuredThreads(), workload.activeThreads(), workload.unusedThreads()));
        }
        return List.copyOf(launches);
    }

    List<CudaBlockTimingComparison> timingComparisons() {
        return CudaBlockTimingComparison.group(summaries());
    }

    List<CudaBenchmarkSummary> summaries() {
        var summaries = new ArrayList<CudaBenchmarkSummary>(plan.workloads().size());
        for (int index = 0; index < plan.workloads().size(); index++) {
            int offset = index * plan.trials();
            var trials = measuredTrials.subList(offset, offset + plan.trials());
            var cpu = statistics(trials, CudaBenchmarkTrial::cpuMilliseconds);
            var spread = statistics(trials, CudaBenchmarkTrial::gpuSpreadMilliseconds);
            var total = statistics(trials, CudaBenchmarkTrial::gpuTotalMilliseconds);
            var speedup = statistics(trials, CudaBenchmarkTrial::speedup);
            if (total.median() <= 0) {
                throw new IllegalStateException("GPU total median must be positive to compare block sizes.");
            }
            double medianSpeedup = cpu.median() / total.median();
            var winner = medianSpeedup > 1 ? CudaBenchmarkSummary.Winner.GPU
                    : medianSpeedup < 1 ? CudaBenchmarkSummary.Winner.CPU : CudaBenchmarkSummary.Winner.TIE;
            summaries.add(new CudaBenchmarkSummary(index + 1, plan.workloads().get(index), plan.warmups(),
                    plan.trials(), cpu, spread, total, speedup, medianSpeedup, winner));
        }
        return List.copyOf(summaries);
    }

    private static CudaBenchmarkSummary.Statistics statistics(List<CudaBenchmarkTrial> trials,
            ToDoubleFunction<CudaBenchmarkTrial> measure) {
        double[] sorted = trials.stream().mapToDouble(measure).sorted().toArray();
        double mean = Arrays.stream(sorted).average().orElseThrow();
        int middle = sorted.length / 2;
        double median = sorted.length % 2 == 0 ? (sorted[middle - 1] + sorted[middle]) / 2 : sorted[middle];
        double variance = Arrays.stream(sorted).map(value -> {
            double difference = value - mean;
            return difference * difference;
        }).average().orElseThrow();
        return new CudaBenchmarkSummary.Statistics(sorted[0], sorted[sorted.length - 1], mean, median,
                Math.sqrt(variance));
    }

    CudaBlockSweepResult {
        Objects.requireNonNull(plan);
        measuredTrials = List.copyOf(measuredTrials);
        if (measuredTrials.size() != plan.measuredExecutions()) {
            throw new IllegalArgumentException("The sweep result does not contain every planned measured trial.");
        }
        for (int index = 0; index < measuredTrials.size(); index++) {
            int caseIndex = index / plan.trials();
            var trial = measuredTrials.get(index);
            if (trial.configurationId() != caseIndex + 1 || trial.trialNumber() != index % plan.trials() + 1
                    || !trial.workload().equals(plan.workloads().get(caseIndex))) {
                throw new IllegalArgumentException("The sweep trials do not match the planned workload order.");
            }
        }
    }
}
