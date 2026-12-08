package cybershield;

import java.util.List;
import java.util.Objects;

/** Completed sweeps contain exactly one ordered group of measured trials per planned case. */
record CudaBlockSweepResult(CudaBlockSweepPlan plan, List<CudaBenchmarkTrial> measuredTrials) {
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
