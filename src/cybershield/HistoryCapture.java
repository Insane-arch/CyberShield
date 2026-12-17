package cybershield;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalDouble;

final class HistoryCapture {
    private HistoryCapture() {}

    static HistoryRecord cpuSimulation(CpuExecutionResult result) {
        var settings = settings(result.workload());
        settings.put("Computation (ns)", Long.toString(result.elapsedNanos()));
        return completed("CPU parallelism", result.mode().toString(), settings, RecordedSimulation.from(result), null);
    }

    static HistoryRecord cpuBenchmark(CpuBenchmarkResult result) {
        var settings = settings(result.plan().workload());
        var repetitions = result.plan().repetitions();
        settings.put("Benchmark worker counts", repetitions.workerCounts().toString());
        settings.put("Warm-ups", Integer.toString(repetitions.warmups()));
        settings.put("Trials", Integer.toString(repetitions.trials()));
        var rows = new ArrayList<RecordedBenchmark.Row>();
        for (var measurement : result.rows()) {
            var series = measurement.series();
            for (int index = 0; index < series.elapsedNanos().size(); index++) {
                rows.add(new RecordedBenchmark.Row(series.mode(), series.kind().name(), "", index + 1,
                        series.elapsedNanos().get(index), series.workers(), null, null, "Verified"));
            }
            rows.add(new RecordedBenchmark.Row(series.mode(), series.kind() + " median", "", null,
                    Math.round(measurement.medianNanos()), series.workers(), optional(measurement.speedup()),
                    measurement.efficiencyPercent().isEmpty() ? null : measurement.efficiencyPercent().getAsDouble() / 100, "Verified"));
        }
        return completed("CPU parallelism", "CPU benchmark", settings, null, new RecordedBenchmark(false, rows));
    }

    static LinkedHashMap<String,String> comparisonSettings(ComparisonRequest request) {
        var load = request.workload();
        var settings = new LinkedHashMap<String, String>();
        settings.put("Topology", load.topology().toString());
        settings.put("Computers", Integer.toString(load.computers()));
        settings.put("Steps", Integer.toString(load.steps()));
        settings.put("Repetitions", Integer.toString(load.repetitions()));
        settings.put("Tasks", Integer.toString(load.tasks()));
        settings.put("CPU workers", Integer.toString(request.cpuWorkers()));
        if (request.modes().contains(ComparisonMode.CUDA_GPU)) {
            settings.put("CUDA block size", Integer.toString(request.cudaBlockSize()));
        }
        if (request.tcp() != null) {
            settings.put("TCP endpoints", request.tcp().endpoints().stream().map(DistributedConfiguration.Endpoint::label).toList().toString());
            settings.put("TCP class directory", request.tcp().classes().toString());
            settings.put("Managed local workers", Boolean.toString(request.manageWorkers()));
            settings.put("TCP connection timeout (ms)", Integer.toString(request.tcp().connectMillis()));
            settings.put("TCP read timeout (ms)", Integer.toString(request.tcp().readMillis()));
        }
        if (request.mpi() != null) {
            settings.put("MPI ranks", Integer.toString(request.mpi().ranks()));
            settings.put("MPI class directory", request.mpi().classes().toString());
        }
        return settings;
    }

    static HistoryRecord comparison(ComparisonRun run) {
        var request = run.request();
        var settings = comparisonSettings(request);
        settings.put("Selected modes", run.rows().stream().map(row -> row.mode().toString()).toList().toString());
        if (!run.note().isBlank()) {
            settings.put("Run note", run.note());
        }
        var rows = new ArrayList<RecordedBenchmark.Row>();
        for (var row : run.rows()) {
            if (row.result() == null) {
                rows.add(new RecordedBenchmark.Row(row.mode().toString(), "Unavailable", "", null,
                        null, null, null, null, row.failure()));
                continue;
            }
            for (var scope : ComparisonTiming.values()) {
                var time = row.result().timings().get(scope);
                if (time != null) {
                    var metrics = ComparisonMetrics.from(run.reference(), row.result(), row.correctness(), scope);
                    String status = row.correctness().level().toString();
                    if (!row.correctness().verified()) {
                        status += " in tasks " + row.correctness().mismatchedTasks();
                    }
                    rows.add(new RecordedBenchmark.Row(row.mode().toString(), scope.toString(), "", null, time.toNanos(),
                            row.mode() == ComparisonMode.CUDA_GPU ? null : row.result().parallelism(),
                            optional(metrics.speedup()), optional(metrics.efficiency()), status));
                }
            }
        }
        return completed("Performance comparison", "Unified comparison", settings, null, new RecordedBenchmark(true, rows));
    }

    private static LinkedHashMap<String, String> settings(CpuWorkload workload) {
        var settings = new LinkedHashMap<String, String>();
        settings.put("Topology", workload.topology().toString());
        settings.put("Computers", Integer.toString(workload.computers()));
        settings.put("Steps", Integer.toString(workload.steps()));
        settings.put("Defence", workload.defence().toString());
        settings.put("Workers", Integer.toString(workload.workers()));
        return settings;
    }

    private static HistoryRecord completed(String workspace, String execution, Map<String, String> settings,
                                           RecordedSimulation simulation, RecordedBenchmark benchmark) {
        return HistoryRecord.completed(Clock.systemUTC(), workspace, execution, settings, simulation, benchmark);
    }

    private static Double optional(OptionalDouble number) {
        return number.isPresent() ? number.getAsDouble() : null;
    }
}
