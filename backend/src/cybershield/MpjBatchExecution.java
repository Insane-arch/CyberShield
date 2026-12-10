package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Launches a verified MPJ batch in a separate local JVM. */
public final class MpjBatchExecution {
    public record Environment(Path mpjHome, Path classes) {
        public Environment {
            mpjHome = mpjHome.toAbsolutePath().normalize();
            classes = classes.toAbsolutePath().normalize();
            if (!Files.isRegularFile(mpjHome.resolve("lib/starter.jar"))
                    || !Files.isRegularFile(mpjHome.resolve("lib/mpj.jar"))) {
                throw new IllegalArgumentException("MPJ_HOME must contain lib/starter.jar and lib/mpj.jar.");
            }
            if (!Files.isDirectory(classes)) {
                throw new IllegalArgumentException("Select the compiled class directory from scripts/build-mpj.ps1.");
            }
        }

        public static Environment discover(Path classes) {
            String configured = System.getenv("MPJ_HOME");
            if (configured == null || configured.isBlank()) {
                throw new IllegalArgumentException("Set MPJ_HOME to the MPJ Express installation.");
            }
            return new Environment(Path.of(configured), classes);
        }
    }

    public record Configuration(Environment environment, int ranks, int computers, int steps, int tasks,
            boolean roundRobin, Duration timeout, MpjOutputLimits outputLimits) {
        public Configuration(Environment environment, int ranks, int computers, int steps, int tasks,
                boolean roundRobin, Duration timeout) {
            this(environment, ranks, computers, steps, tasks, roundRobin, timeout, MpjOutputLimits.DEFAULT);
        }

        public Configuration {
            Objects.requireNonNull(environment, "environment");
            Objects.requireNonNull(timeout, "timeout");
            Objects.requireNonNull(outputLimits, "outputLimits");
            MpjProcess.validateLimits(ranks, timeout);
            DistributedBatch.chainWorkload(computers, steps, tasks);
        }
    }

    public record Run(MpjBatchResult result, Duration processElapsed, List<String> output, MpjOutputStats outputStats) {
        public Run(MpjBatchResult result, Duration processElapsed, List<String> output) {
            this(result, processElapsed, output, MpjOutputStats.NONE);
        }

        public Run {
            output = List.copyOf(output);
        }
    }

    private MpjBatchExecution() {
    }

    /** Runs synchronously with bounded progress delivery on a separate observer thread. */
    public static Run run(Configuration configuration, Consumer<String> onOutput)
            throws IOException, InterruptedException {
        Objects.requireNonNull(onOutput, "onOutput");
        Path classes = configuration.environment().classes();
        if (!Files.isRegularFile(classes.resolve("mpi/cybershieldmpi/BatchSimulation.class"))
                || !Files.isRegularFile(classes.resolve("cybershield/MpjBatchResult.class"))) {
            throw new IOException("Run the MPJ build to compile BatchSimulation and MpjBatchResult.");
        }
        var arguments = new ArrayList<>(List.of(Integer.toString(configuration.computers()),
                Integer.toString(configuration.steps()), Integer.toString(configuration.tasks()), "--structured"));
        if (configuration.roundRobin()) {
            arguments.add("--round-robin");
        }
        var launched = MpjProcess.run(configuration.environment(), configuration.ranks(), configuration.timeout(),
                "BatchSimulation", arguments, configuration.outputLimits(), onOutput);
        return new Run(parse(configuration, launched), launched.processElapsed(), launched.output(),
                launched.outputStats());
    }

    private static MpjBatchResult parse(Configuration configuration, MpjProcess.Run launch) throws IOException {
        List<String> output = launch.output();
        if (MpjProcess.rankFailed(output)) {
            throw new MpjExecutionException(MpjExecutionException.Reason.RANK_FAILURE, "BatchSimulation", 0,
                    "Unverified MPJ result: an MPJ rank reported an execution error.", null, output, launch.outputStats());
        }
        try {
            MpjBatchResult result = MpjBatchResult.parse(output);
            String marker = "All " + configuration.tasks() + " batch results match local and expected totals.";
            if (!output.contains(marker) || result.ranks() != configuration.ranks()
                    || result.computers() != configuration.computers() || result.steps() != configuration.steps()
                    || result.tasks().size() != configuration.tasks() || result.roundRobin() != configuration.roundRobin()) {
                throw new IllegalArgumentException("MPJ output did not verify the requested configuration.");
            }
            return result;
        } catch (IllegalArgumentException failure) {
            throw new MpjExecutionException(MpjExecutionException.Reason.INVALID_RESULT, "BatchSimulation", 0,
                    "Unverified MPJ result: " + failure.getMessage(), failure, output, launch.outputStats());
        }
    }
}
