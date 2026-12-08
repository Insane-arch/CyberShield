package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/** Launches a single verified partitioned graph without a compile-time MPJ dependency. */
public final class MpjGraphExecution {
    public record Configuration(MpjBatchExecution.Environment environment, int ranks, int computers, int steps,
            int scenario, MpjGraphResult.Exchange exchange, boolean converge, Duration timeout) {
        public Configuration {
            Objects.requireNonNull(environment, "environment");
            Objects.requireNonNull(exchange, "exchange");
            Objects.requireNonNull(timeout, "timeout");
            MpjProcess.validateLimits(ranks, timeout);
            new DistributedBatch.Task(computers, steps, scenario);
        }
    }

    public record Run(UUID executionId, MpjGraphResult result, Duration processElapsed, List<String> output) {
        public Run {
            output = List.copyOf(output);
        }
    }

    private MpjGraphExecution() {
    }

    /** Streams launcher output on a reader thread and returns verified metrics on success. */
    public static Run run(Configuration configuration, Consumer<String> onOutput)
            throws IOException, InterruptedException {
        Objects.requireNonNull(onOutput, "onOutput");
        var environment = configuration.environment();
        if (!Files.isRegularFile(environment.classes().resolve("mpi/cybershieldmpi/GraphSimulation.class"))) {
            throw new IOException("Run the MPJ build to compile GraphSimulation.");
        }
        var arguments = new ArrayList<>(List.of(Integer.toString(configuration.computers()),
                Integer.toString(configuration.steps()), Integer.toString(configuration.scenario()),
                configuration.exchange().name().toLowerCase(Locale.ROOT)));
        if (configuration.converge()) {
            arguments.add("--converge");
        }
        UUID execution = UUID.randomUUID();
        var process = MpjProcess.run(environment, configuration.ranks(), configuration.timeout(), "GraphSimulation",
                arguments, onOutput);
        try {
            if (MpjProcess.rankFailed(process.output())) {
                throw new IllegalArgumentException("An MPJ rank reported an execution error.");
            }
            var result = MpjGraphResult.parse(process.output());
            if (result.ranks().size() != configuration.ranks() || result.computers() != configuration.computers()
                    || result.requestedSteps() != configuration.steps() || result.scenario() != configuration.scenario()
                    || result.exchange() != configuration.exchange() || result.converge() != configuration.converge()) {
                throw new IllegalArgumentException("Graph output disagrees with the requested configuration.");
            }
            return new Run(execution, result, process.processElapsed(), process.output());
        } catch (IllegalArgumentException failure) {
            throw new IOException("Unverified MPJ graph: " + failure.getMessage(), failure);
        }
    }
}
