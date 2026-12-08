package cybershield;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;

/** One repeated CUDA workload using the benchmark script's full propagation budget. */
record CudaBenchmarkConfig(int computers, int blockSize, int warmups, int trials,
                           Optional<Path> trialCsv, Optional<Path> summaryCsv) {
    static final int MAX_WARMUPS = 20;
    static final int MAX_TRIALS = 100;
    static final int DEFAULT_WARMUPS = 2;
    static final int DEFAULT_TRIALS = 5;

    CudaBenchmarkConfig {
        CudaSimulationConfig.validateComputers(computers);
        CudaSimulationConfig.validateBlockSize(blockSize);
        validateRunCounts(warmups, trials);
        trialCsv = trialCsv.map(CudaBenchmarkConfig::normalizeCsv);
        summaryCsv = summaryCsv.map(CudaBenchmarkConfig::normalizeCsv);
        if (trialCsv.isPresent() && summaryCsv.isPresent()
                && trialCsv.get().toString().equalsIgnoreCase(summaryCsv.get().toString())) {
            throw new IllegalArgumentException("Trial and summary CSV paths must differ.");
        }
    }

    static void validateRunCounts(int warmups, int trials) {
        if (warmups < 0 || warmups > MAX_WARMUPS) {
            throw new IllegalArgumentException("Warm-ups must be between 0 and " + MAX_WARMUPS + ".");
        }
        if (trials < 1 || trials > MAX_TRIALS) {
            throw new IllegalArgumentException("Measured trials must be between 1 and " + MAX_TRIALS + ".");
        }
    }

    int steps() {
        return CudaSimulationConfig.recommendedSteps(computers);
    }

    int totalExecutions() {
        return warmups + trials;
    }

    private static Path normalizeCsv(Path path) {
        Path absolute = path.toAbsolutePath().normalize();
        Path name = absolute.getFileName();
        if (name == null || !name.toString().toLowerCase(Locale.ROOT).endsWith(".csv")) {
            throw new IllegalArgumentException("Benchmark exports require a .csv filename.");
        }
        return absolute;
    }
}
