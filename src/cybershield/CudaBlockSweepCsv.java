package cybershield;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;

final class CudaBlockSweepCsv {
    static final String TRIAL_FILE = "trials.csv";
    static final String SUMMARY_FILE = "summary.csv";

    private CudaBlockSweepCsv() {}

    static CudaBlockSweepResult readBundle(Path directory) throws IOException {
        var trials = CudaBenchmarkTrialCsv.read(directory.resolve(TRIAL_FILE)).stream()
                .sorted(Comparator.comparingInt(CudaBenchmarkTrial::configurationId)
                        .thenComparingInt(CudaBenchmarkTrial::trialNumber)).toList();
        var summaries = CudaBenchmarkSummaryCsv.read(directory.resolve(SUMMARY_FILE)).stream()
                .sorted(Comparator.comparingInt(CudaBenchmarkSummary::configurationId)).toList();
        if (summaries.isEmpty()) {
            throw new IOException("The block-size bundle contains no configurations.");
        }
        var first = summaries.get(0);
        var workloads = summaries.stream().map(CudaBenchmarkSummary::workload).toList();
        if (new HashSet<>(workloads).size() != workloads.size()
                || summaries.stream().anyMatch(summary -> summary.trials() != first.trials()
                        || summary.warmups() != first.warmups())) {
            throw new IOException("The block-size bundle has duplicate workloads or inconsistent repetition counts.");
        }
        try {
            var plan = new CudaBlockSweepPlan(workloads, first.warmups(), first.trials());
            var result = new CudaBlockSweepResult(plan, trials);
            if (!result.summaries().equals(summaries)) {
                throw new IOException("The bundle summary does not match its measured trials.");
            }
            return result;
        } catch (IllegalArgumentException | IllegalStateException failure) {
            throw new IOException("Invalid block-size bundle. " + failure.getMessage(), failure);
        }
    }

    /** Publish both files together in a new directory. An existing directory is preserved. */
    static void writeBundle(Path output, CudaBlockSweepResult result) throws IOException {
        Path target = output.toAbsolutePath().normalize();
        Path parent = target.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new IOException("The sweep export needs an existing parent directory.");
        }
        var summaries = result.summaries();
        Path pending = Files.createTempDirectory(parent, ".cybershield-sweep-");
        try {
            var rows = new ArrayList<String>(result.measuredTrials().size() + 1);
            rows.add(String.join(",", CudaBenchmarkTrialCsv.HEADERS));
            for (var trial : result.measuredTrials()) {
                var columns = workloadColumns(trial.configurationId(), trial.workload());
                add(columns, trial.trialNumber(), trial.cpuMilliseconds(), trial.gpuSpreadMilliseconds(),
                        trial.gpuTotalMilliseconds(), trial.speedup(), "PASS");
                rows.add(String.join(",", columns));
            }
            Files.write(pending.resolve(TRIAL_FILE), rows, StandardCharsets.UTF_8);

            rows.clear();
            rows.add(String.join(",", CudaBenchmarkSummaryCsv.HEADERS));
            for (var summary : summaries) {
                var columns = workloadColumns(summary.configurationId(), summary.workload());
                add(columns, summary.warmups(), summary.trials());
                addStatistics(columns, summary.cpu());
                addStatistics(columns, summary.gpuSpread());
                addStatistics(columns, summary.gpuTotal());
                addStatistics(columns, summary.trialSpeedup());
                add(columns, summary.medianBasedSpeedup(), summary.winner(), "PASS");
                rows.add(String.join(",", columns));
            }
            Files.write(pending.resolve(SUMMARY_FILE), rows, StandardCharsets.UTF_8);
            Files.move(pending, target);
        } finally {
            Files.deleteIfExists(pending.resolve(TRIAL_FILE));
            Files.deleteIfExists(pending.resolve(SUMMARY_FILE));
            Files.deleteIfExists(pending);
        }
    }

    private static List<String> workloadColumns(int id, CudaSimulationConfig workload) {
        var columns = new ArrayList<String>();
        add(columns, id, workload.computers(), workload.steps(), workload.blockSize());
        return columns;
    }

    private static void addStatistics(List<String> fields, CudaBenchmarkSummary.Statistics statistics) {
        add(fields, statistics.minimum(), statistics.maximum(), statistics.mean(), statistics.median(),
                statistics.standardDeviation());
    }

    private static void add(List<String> fields, Object... values) {
        for (Object value : values) {
            fields.add(value.toString());
        }
    }
}
