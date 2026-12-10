package cybershield;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

final class ExternalHistoryCapture {

    private ExternalHistoryCapture() {}

    static HistoryRecord cudaSimulation(
            CudaSimulationResult result) {

        var config = result.configuration();

        var settings = dimensions(
                config.computers(),
                config.steps());

        settings.put(
                "Block size",
                Integer.toString(config.blockSize()));

        settings.put(
                "GPU",
                result.geometry().deviceName());

        var rows = result.scenarios().stream()
                .map(row -> new RecordedSimulation.Row(
                        row.scenario().label(
                                config.computers() / 2 + 1),
                        null,
                        config.computers(),
                        null,
                        row.gpuCompromised(),
                        row.statesMatch()
                                && row.expectedStatesMatch()
                                ? "CPU/GPU and expected state match"
                                : "State mismatch"))
                .toList();

        return HistoryRecord.completed(
                Clock.systemUTC(),
                "CUDA / GPU",
                "CUDA simulation",
                settings,
                new RecordedSimulation(rows),
                null);
    }

    static HistoryRecord cudaBenchmark(
            CudaBenchmarkConfig config,
            List<CudaBenchmarkTrial> trials) {

        var settings = dimensions(
                config.computers(),
                config.steps());

        settings.put(
                "Block size",
                Integer.toString(config.blockSize()));

        settings.put(
                "Warm-ups",
                Integer.toString(config.warmups()));

        settings.put(
                "Trials",
                Integer.toString(config.trials()));

        return cudaTimings(
                "CUDA benchmark",
                settings,
                trials);
    }

    static HistoryRecord blockSweep(
            CudaBlockSweepResult result) {

        var settings =
                new LinkedHashMap<String, String>();

        settings.put("Topology", "Chain");

        settings.put(
                "Workloads",
                result.plan().workloads().stream()
                        .map(ExternalHistoryCapture::workloadLabel)
                        .toList().toString());

        settings.put(
                "Warm-ups",
                Integer.toString(result.plan().warmups()));

        settings.put(
                "Trials",
                Integer.toString(result.plan().trials()));

        return cudaTimings(
                "Block-size sweep",
                settings,
                result.measuredTrials());
    }

    private static HistoryRecord cudaTimings(
            String execution,
            LinkedHashMap<String, String> settings,
            List<CudaBenchmarkTrial> trials) {

        var rows =
                new ArrayList<RecordedBenchmark.Row>();

        for (var trial : trials) {

            String workload =
                    workloadLabel(trial.workload());

            int number = trial.trialNumber();

            rows.add(timing(
                    "Native CPU",
                    "Computation",
                    workload,
                    number,
                    trial.cpuMilliseconds(),
                    null));

            rows.add(timing(
                    "CUDA GPU",
                    "Propagation",
                    workload,
                    number,
                    trial.gpuSpreadMilliseconds(),
                    null));

            rows.add(timing(
                    "CUDA GPU",
                    "Including transfers",
                    workload,
                    number,
                    trial.gpuTotalMilliseconds(),
                    trial.gpuTotalMilliseconds() == 0
                            || trial.cpuMilliseconds() == 0
                            ? null
                            : trial.speedup()));
        }

        return HistoryRecord.completed(
                Clock.systemUTC(),
                "CUDA / GPU",
                execution,
                settings,
                null,
                new RecordedBenchmark(false, rows));
    }

    private static RecordedBenchmark.Row timing(
            String mode,
            String scope,
            String workload,
            int trial,
            double milliseconds,
            Double speedup) {

        return new RecordedBenchmark.Row(
                mode,
                scope,
                workload,
                trial,
                ComparisonTiming.fromMilliseconds(
                        milliseconds).toNanos(),
                null,
                speedup,
                null,
                "Verified");
    }

    private static String workloadLabel(
            CudaSimulationConfig workload) {

        return workload.computers()
                + " computers / "
                + workload.steps()
                + " steps / block "
                + workload.blockSize();
    }

    static HistoryRecord distributed(
            DistributedComparison comparison,
            DistributedConfiguration tcp,
            MpjConfiguration mpi,
            boolean managed) {

        var result = comparison.result();

        var settings = dimensions(
                result.computers(),
                result.steps());

        settings.put(
                "Tasks",
                Integer.toString(result.tasks().size()));

        settings.put(
                "Local computation (ns)",
                Long.toString(
                        comparison.localCompute().toNanos()));

        settings.put(
                "Process time (ns)",
                Long.toString(
                        result.elapsed().toNanos()));

        String execution;

        if (mpi != null) {

            execution = mpi.cluster()
                    ? "Physical MPI batch"
                    : "Local MPI batch";

            settings.put(
                    "Ranks",
                    Integer.toString(mpi.ranks()));

            settings.put(
                    "Class directory",
                    mpi.classes().toString());

            settings.put(
                    "Execution mode",
                    mpi.executionLabel());

            settings.put(
                    "MPI device",
                    mpi.device());

            if (mpi.cluster()) {

                settings.put(
                        "Machines file",
                        mpi.machinesFile().toString());
            }

        } else {

            execution = "TCP worker comparison";

            settings.put(
                    "Worker endpoints",
                    tcp.endpoints().stream()
                            .map(DistributedConfiguration.Endpoint::label)
                            .toList().toString());

            settings.put(
                    "Class directory",
                    tcp.classes().toString());

            settings.put(
                    "Managed local workers",
                    Boolean.toString(managed));

            settings.put(
                    "Connection timeout (ms)",
                    Integer.toString(tcp.connectMillis()));

            settings.put(
                    "Read timeout (ms)",
                    Integer.toString(tcp.readMillis()));
        }

        var rows = result.tasks().stream()
                .map(task -> new RecordedSimulation.Row(
                        task.defence()
                                + " · " + task.executor(),
                        null,
                        result.computers(),
                        null,
                        task.remote(),
                        "Local count matched"))
                .toList();

        return HistoryRecord.completed(
                Clock.systemUTC(),
                "Distributed",
                execution,
                settings,
                new RecordedSimulation(rows),
                null);
    }

    private static LinkedHashMap<String, String> dimensions(
            int computers, int steps) {

        var settings =
                new LinkedHashMap<String, String>();

        settings.put("Topology", "Chain");

        settings.put(
                "Computers",
                Integer.toString(computers));

        settings.put(
                "Steps",
                Integer.toString(steps));

        return settings;
    }
}