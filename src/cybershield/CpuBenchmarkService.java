package cybershield;

import java.util.ArrayList;
import java.util.List;

final class CpuBenchmarkService {
    private final CpuExecutionService single = new CpuExecutionService();

    @FunctionalInterface
    interface Measurement {
        long measure() throws InterruptedException;
    }

    CpuTimingSeries sequentialBaseline(CpuBenchmarkPlan plan) throws InterruptedException {
        var workload = plan.baseline();
        var mode = CpuExecutionResult.Mode.SEQUENTIAL;
        var reference = single.run(workload, mode);
        return measureStep(plan.repetitions(), workload, mode, reference);
    }

    private CpuTimingSeries measureStep(CpuBenchmarkConfig config, CpuWorkload workload,
                                        CpuExecutionResult.Mode mode, CpuExecutionResult reference)
            throws InterruptedException {
        var samples = repeat(config, () -> {
            var result = single.run(workload, mode);
            if (!result.states().equals(reference.states()) || !result.history().equals(reference.history())) {
                throw new IllegalStateException("CPU timing run changed containment outcomes.");
            }
            return result.elapsedNanos();
        });
        return new CpuTimingSeries(CpuTimingSeries.Kind.STEP, mode.toString(),
                mode == CpuExecutionResult.Mode.SEQUENTIAL ? 1 : workload.workers(), samples);
    }

    static List<Long> repeat(CpuBenchmarkConfig config, Measurement measurement) throws InterruptedException {
        var measured = new ArrayList<Long>(config.trials());
        for (int index = -config.warmups(); index < config.trials(); index++) {
            if (Thread.currentThread().isInterrupted()) {
                throw new InterruptedException("CPU benchmark interrupted.");
            }
            long elapsed = measurement.measure();
            if (elapsed < 0) {
                throw new IllegalStateException("CPU measurement must be nonnegative.");
            }
            if (index >= 0) {
                measured.add(elapsed);
            }
        }
        return List.copyOf(measured);
    }
}
