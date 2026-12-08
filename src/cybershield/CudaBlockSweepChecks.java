package cybershield;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;

public final class CudaBlockSweepChecks {
    private CudaBlockSweepChecks() {}

    public static void main(String[] args) throws Exception {
        checkBoundaries();
        checkExecution();
        checkCsvBundle();
        System.out.println("CUDA block-size sweep checks passed.");
    }

    private static void checkBoundaries() {
        var config = new CudaBlockSweepConfig(List.of(3, 10000), List.of(32, 1024), 20, 100);
        var plan = new CudaBlockSweepPlan(config.workloads(), config.warmups(), config.trials());
        require(plan.workloads().get(0).steps() == 2 && plan.workloads().get(3).steps() == 9999,
                "full propagation budgets at minimum and maximum computer counts");
        require(plan.workloads().get(3).gpuBlocks() == 10 && plan.workloads().get(3).unusedThreads() == 240,
                "launch geometry at largest supported chain");
        require(plan.measuredExecutions() == 400 && plan.totalExecutions() == 480, "maximum repetitions");
        rejects(() -> new CudaBlockSweepConfig(List.of(), List.of(32), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3, 3), List.of(32), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(2), List.of(32), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(10001), List.of(32), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(48), 0, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(32), -1, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(32), 21, 1));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(32), 0, 0));
        rejects(() -> new CudaBlockSweepConfig(List.of(3), List.of(32), 0, 101));
    }

    private static void checkExecution() throws Exception {
        var plan = fixturePlan();
        var observed = new ArrayList<CudaSimulationConfig>();
        var result = new CudaBlockSweepService(workload -> {
            observed.add(workload);
            return fixture(workload);
        }).run(plan);
        var first = plan.workloads().get(0);
        var second = plan.workloads().get(1);
        require(observed.equals(List.of(first, first, first, second, second, second)), "native trial order");
        require(result.measuredTrials().size() == 4
                && result.measuredTrials().get(3).trialNumber() == 2, "warm-ups excluded and trials indexed");
        require(result.timingComparisons().get(0).fastestGpuTotalBlocks().equals(List.of(64))
                && result.timingComparisons().get(0).fastestGpuPropagationBlocks().equals(List.of(32, 64)),
                "correct ranking and tie handling");

        var failedWorkloads = new ArrayList<CudaSimulationConfig>();
        try {
            new CudaBlockSweepService(workload -> {
                failedWorkloads.add(workload);
                if (failedWorkloads.size() == 2) {
                    throw new IOException("Test failure.");
                }
                return fixture(workload);
            }).run(plan);
            throw new AssertionError("Expected block-sweep failure.");
        } catch (IOException expected) {
            require(expected.getMessage().contains("trial 1") && failedWorkloads.equals(List.of(first, first)),
                    "no later trial launched after an execution failure");
        }
    }

    private static void checkCsvBundle() throws Exception {
        Path directory = Files.createTempDirectory("CyberShield CSV (test) ");
        try {
            Path output = directory.resolve("measured results");
            var result = new CudaBlockSweepService(CudaBlockSweepChecks::fixture).run(fixturePlan());
            CudaBlockSweepCsv.writeBundle(output, result);
            var trials = output.resolve(CudaBlockSweepCsv.TRIAL_FILE);
            var summary = output.resolve(CudaBlockSweepCsv.SUMMARY_FILE);
            require(CudaBenchmarkTrialCsv.read(trials).equals(result.measuredTrials()), "trial export round trip");
            require(CudaBenchmarkSummaryCsv.read(summary).equals(result.summaries()), "summary export round trip");

            try {
                CudaBlockSweepCsv.writeBundle(output, result);
                throw new AssertionError("Expected export collision.");
            } catch (FileAlreadyExistsException expected) {
                require(CudaBenchmarkTrialCsv.read(trials).equals(result.measuredTrials())
                            && CudaBenchmarkSummaryCsv.read(summary).equals(result.summaries()),
                        "an existing bundle remains readable and unchanged");
                try (var siblings = Files.list(directory)) {
                    require(siblings.toList().equals(List.of(output)), "temporary export directory removed");
                }
            }
        } finally {
            try (var children = Files.walk(directory)) {
                for (Path path : children.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static CudaBlockSweepPlan fixturePlan() {
        return new CudaBlockSweepPlan(List.of(new CudaSimulationConfig(3, 2, 32),
                new CudaSimulationConfig(3, 2, 64)), 1, 2);
    }

    private static CudaSimulationResult fixture(CudaSimulationConfig workload) {
        var scenarios = new ArrayList<CudaSimulationResult.ScenarioResult>();
        for (var scenario : CudaSimulationResult.Scenario.values()) {
            int compromised = scenario == CudaSimulationResult.Scenario.NO_DEFENCE ? 3 : 1;
            scenarios.add(new CudaSimulationResult.ScenarioResult(scenario, compromised, compromised, true, true));
        }
        double gpuTotal = workload.blockSize() == 32 ? 4 : 2;
        var geometry = new CudaSimulationResult.LaunchGeometry("Synthetic device", workload.gpuBlocks(),
                workload.blockSize(), workload.configuredThreads(), workload.activeThreads(), workload.unusedThreads(), 1024);
        var timing = new CudaSimulationResult.Timing(2, 1, gpuTotal, OptionalDouble.of(2 / gpuTotal));
        return new CudaSimulationResult(workload, geometry, scenarios, List.of(), timing);
    }

    private static void rejects(Runnable work) {
        try {
            work.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted invalid block-size sweep configuration.");
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
