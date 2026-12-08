package cybershield;

import java.util.ArrayList;
import java.util.List;

final class CpuBenchmarkService {
    private final CpuBatchExecutionService batch = new CpuBatchExecutionService();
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

    CpuBenchmarkResult run(CpuBenchmarkPlan plan) throws InterruptedException {
        var measured = new ArrayList<CpuTimingSeries>();
        measured.add(sequentialBaseline(plan));
        measured.addAll(dataParallelTimings(plan));
        var workloads = plan.scenarioBatch();
        var reference = batch.run(workloads, CpuBatchExecutionService.Schedule.SEQUENTIAL, 1);
        for (var schedule : CpuBatchExecutionService.Schedule.values()) {
            measured.addAll(measureSchedule(plan, workloads, schedule, reference));
        }
        return new CpuBenchmarkResult(plan, measured);
    }

    private List<CpuTimingSeries> measureSchedule(CpuBenchmarkPlan plan, List<CpuWorkload> workloads,
            CpuBatchExecutionService.Schedule schedule, CpuBatchExecutionService.Result reference)
            throws InterruptedException {
        var series = new ArrayList<CpuTimingSeries>();
        var counts = schedule == CpuBatchExecutionService.Schedule.SEQUENTIAL ? List.of(1)
                : plan.repetitions().workerCounts().stream().map(workers -> Math.min(workers, workloads.size()))
                        .distinct().toList();
        for (int workers : counts) {
            var measurements = repeat(plan.repetitions(), () -> {
                var measured = batch.run(workloads, schedule, workers);
                if (!measured.scenarios().equals(reference.scenarios())) {
                    throw new IllegalStateException("CPU scheduling timing changed scenario outcomes.");
                }
                return measured.elapsedNanos();
            });
            series.add(new CpuTimingSeries(CpuTimingSeries.Kind.SCENARIO_BATCH, schedule.toString(),
                    workers, measurements));
        }
        return List.copyOf(series);
    }

    List<CpuTimingSeries> dataParallelTimings(CpuBenchmarkPlan plan) throws InterruptedException {
        var reference = single.run(plan.baseline(), CpuExecutionResult.Mode.SEQUENTIAL);
        var timings = new ArrayList<CpuTimingSeries>();
        for (var workload : plan.stepWorkloads()) {
            timings.add(measureStep(plan.repetitions(), workload, CpuExecutionResult.Mode.PER_STEP, reference));
            timings.add(measureStep(plan.repetitions(), workload, CpuExecutionResult.Mode.POOLED, reference));
        }
        return List.copyOf(timings);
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
