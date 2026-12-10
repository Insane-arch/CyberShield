package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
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
            int scenario, MpjGraphResult.Exchange exchange, boolean converge, boolean verifySteps, Duration timeout,
            MpjOutputLimits outputLimits) {
        public Configuration(MpjBatchExecution.Environment environment, int ranks, int computers, int steps,
                int scenario, MpjGraphResult.Exchange exchange, boolean converge, Duration timeout) {
            this(environment, ranks, computers, steps, scenario, exchange, converge, false, timeout);
        }

        public Configuration(MpjBatchExecution.Environment environment, int ranks, int computers, int steps,
                int scenario, MpjGraphResult.Exchange exchange, boolean converge, boolean verifySteps, Duration timeout) {
            this(environment, ranks, computers, steps, scenario, exchange, converge, verifySteps, timeout,
                    MpjOutputLimits.DEFAULT);
        }

        public Configuration {
            Objects.requireNonNull(environment, "environment");
            Objects.requireNonNull(exchange, "exchange");
            Objects.requireNonNull(timeout, "timeout");
            Objects.requireNonNull(outputLimits, "outputLimits");
            MpjProcess.validateLimits(ranks, timeout);
            new DistributedBatch.Task(computers, steps, scenario);
        }
    }

    public record Run(UUID executionId, MpjGraphResult result, Duration processElapsed, List<String> output,
            int verifiedSnapshots, MpjOutputStats outputStats, List<MpjRankEvent> rankEvents) {
        public Run(UUID executionId, MpjGraphResult result, Duration processElapsed, List<String> output) {
            this(executionId, result, processElapsed, output, 0);
        }

        public Run(UUID executionId, MpjGraphResult result, Duration processElapsed, List<String> output,
                int verifiedSnapshots) {
            this(executionId, result, processElapsed, output, verifiedSnapshots, MpjOutputStats.NONE);
        }

        public Run(UUID executionId, MpjGraphResult result, Duration processElapsed, List<String> output,
                int verifiedSnapshots, MpjOutputStats outputStats) {
            this(executionId, result, processElapsed, output, verifiedSnapshots, outputStats, List.of());
        }

        public Run {
            output = List.copyOf(output);
            rankEvents = List.copyOf(rankEvents);
        }

        public List<MpjRankEvent> rankEventsFor(int rank) {
            return rankEvents.stream().filter(event -> event.rank() == rank).toList();
        }

        public Path exportRankEventsCsv(Path destination) throws IOException {
            try (var writer = Files.newBufferedWriter(destination, StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE)) {
                writer.write("executionId,sequence,rank,phase,completedSteps,schemaVersion");
                writer.newLine();
                int sequence = 0;
                for (var event : rankEvents) {
                    writer.write(executionId + "," + ++sequence + "," + event.rank() + "," + event.phase() + ","
                            + event.completedSteps() + ",1");
                    writer.newLine();
                }
            }
            return destination;
        }
    }

    public record Checkpoints(Path saveDirectory, int interval, Path resumeDirectory) {
        public Checkpoints {
            if ((saveDirectory == null && interval != 0) || (saveDirectory != null && (interval < 1 || interval > 1000))) {
                throw new IllegalArgumentException("Use a save directory with an interval of 1 to 1000 steps.");
            }
            if (saveDirectory != null) {
                saveDirectory = saveDirectory.toAbsolutePath().normalize();
            }
            if (resumeDirectory != null) {
                resumeDirectory = resumeDirectory.toAbsolutePath().normalize();
            }
        }
    }

    public record SavedCheckpoint(Path file, GraphCheckpoint.Snapshot snapshot, Duration processElapsed,
            List<String> output, MpjOutputStats outputStats) {
        public SavedCheckpoint(Path file, GraphCheckpoint.Snapshot snapshot, Duration processElapsed,
                List<String> output) {
            this(file, snapshot, processElapsed, output, MpjOutputStats.NONE);
        }

        public SavedCheckpoint {
            output = List.copyOf(output);
        }
    }

    private MpjGraphExecution() {
    }

    /** Delivers bounded launcher output and returns verified metrics on success. */
    public static Run run(Configuration configuration, Consumer<String> onOutput)
            throws IOException, InterruptedException {
        return run(configuration, new Checkpoints(null, 0, null), onOutput);
    }

    /** Runs a graph with optional periodic checkpoints and optional restart in a fresh MPJ process. */
    public static Run run(Configuration configuration, Checkpoints checkpoints, Consumer<String> onOutput)
            throws IOException, InterruptedException {
        return run(configuration, checkpoints, onOutput, null);
    }

    public static Run runWithRankProgress(Configuration configuration, Checkpoints checkpoints, Consumer<String> onOutput,
            Consumer<MpjRankEvent> onRankProgress) throws IOException, InterruptedException {
        return run(configuration, checkpoints, onOutput, Objects.requireNonNull(onRankProgress, "onRankProgress"));
    }

    private static Run run(Configuration configuration, Checkpoints checkpoints, Consumer<String> onOutput,
            Consumer<MpjRankEvent> onRankProgress) throws IOException, InterruptedException {
        Objects.requireNonNull(onOutput, "onOutput");
        UUID execution = UUID.randomUUID();
        boolean rankProgress = onRankProgress != null;
        Consumer<String> observer = rankProgress ? line -> {
            onOutput.accept(line);
            if (MpjRankEvent.isEvent(line)) {
                MpjRankEvent event;
                try {
                    event = MpjRankEvent.parse(line);
                } catch (IllegalArgumentException malformed) {
                    // Retained records are validated before returning the graph result.
                    return;
                }
                onRankProgress.accept(event);
            }
        } : onOutput;
        var process = launch(configuration, checkpoints, false, rankProgress, observer);
        try {
            var result = MpjGraphResult.parse(process.output());
            if (result.ranks().size() != configuration.ranks() || result.computers() != configuration.computers()
                    || result.requestedSteps() != configuration.steps() || result.scenario() != configuration.scenario()
                    || result.exchange() != configuration.exchange() || result.converge() != configuration.converge()) {
                throw new IllegalArgumentException("Graph output disagrees with the requested configuration.");
            }
            String prefix = MpjGraphResult.CHECKPOINT_RESTORED_PREFIX;
            var restoreRows = process.output().stream().filter(line -> line.startsWith(prefix)).toList();
            if (checkpoints.resumeDirectory() == null
                    ? result.startingStep() != 0 || !restoreRows.isEmpty()
                    : !restoreRows.equals(List.of(prefix + result.startingStep()))) {
                throw new IllegalArgumentException("Graph output disagrees with the requested restore.");
            }
            if (checkpoints.saveDirectory() != null) {
                var saved = readSaved(configuration, checkpoints, process);
                if (saved.snapshot().completedSteps() != result.simulatedSteps()) {
                    throw new IllegalArgumentException("Final graph step does not match its saved checkpoint.");
                }
            }
            int snapshots = verifySnapshotReport(configuration, result, process.output());
            List<MpjRankEvent> events = process.output().stream().filter(MpjRankEvent::isEvent).map(MpjRankEvent::parse).toList();
            if (rankProgress) {
                MpjRankEvent.verifyCompleted(events, result.ranks().size(), result.startingStep(), result.simulatedSteps(),
                        checkpoints.resumeDirectory() != null);
            } else if (!events.isEmpty()) {
                throw new IllegalArgumentException("Graph output includes unrequested rank progress.");
            }
            return new Run(execution, result, process.processElapsed(), process.output(), snapshots, process.outputStats(),
                    events);
        } catch (IllegalArgumentException failure) {
            throw new MpjExecutionException(MpjExecutionException.Reason.INVALID_RESULT, "GraphSimulation", 0,
                    "Unverified MPJ graph: " + failure.getMessage(), failure, process.output(), process.outputStats());
        }
    }

    public static SavedCheckpoint saveAndStop(Configuration configuration, Checkpoints checkpoints,
            Consumer<String> onOutput) throws IOException, InterruptedException {
        if (checkpoints.saveDirectory() == null) {
            throw new IllegalArgumentException("A save directory is required to stop after a checkpoint.");
        }
        var process = launch(configuration, checkpoints, true, false, onOutput);
        var saved = readSaved(configuration, checkpoints, process);
        if (process.output().contains(MpjGraphResult.VERIFIED)
                || !process.output().contains(MpjGraphResult.CHECKPOINT_STOPPED_PREFIX + saved.snapshot().completedSteps())) {
            throw new IOException("MPJ did not verify a stop after the saved graph checkpoint.");
        }
        return saved;
    }

    private static SavedCheckpoint readSaved(Configuration configuration, Checkpoints checkpoints, MpjProcess.Run process)
            throws IOException {
        Path file = checkpoints.saveDirectory().resolve(GraphCheckpoint.FILE_NAME);
        var workload = new GraphCheckpoint.Workload(configuration.computers(), configuration.steps(), configuration.scenario());
        var snapshot = GraphCheckpoint.read(file, workload);
        if (!process.output().contains(MpjGraphResult.CHECKPOINT_SAVED_PREFIX + snapshot.completedSteps())) {
            throw new IOException("MPJ did not report the persisted graph checkpoint.");
        }
        return new SavedCheckpoint(file, snapshot, process.processElapsed(), process.output(), process.outputStats());
    }

    private static MpjProcess.Run launch(Configuration configuration, Checkpoints checkpoints, boolean stop, boolean rankEvents,
            Consumer<String> onOutput) throws IOException, InterruptedException {
        Objects.requireNonNull(onOutput, "onOutput");
        var environment = configuration.environment();
        if (!Files.isRegularFile(environment.classes().resolve("mpi/cybershieldmpi/GraphSimulation.class"))
                || !Files.isRegularFile(environment.classes().resolve("cybershield/MpjGraphResult.class"))) {
            throw new IOException("Run the MPJ build to compile GraphSimulation and MpjGraphResult.");
        }
        var arguments = new ArrayList<>(List.of(Integer.toString(configuration.computers()),
                Integer.toString(configuration.steps()), Integer.toString(configuration.scenario()),
                configuration.exchange().name().toLowerCase(Locale.ROOT)));
        if (configuration.converge()) {
            arguments.add("--converge");
        }
        if (configuration.verifySteps()) {
            arguments.add("--verify-steps");
        }
        if (checkpoints.saveDirectory() != null) {
            arguments.addAll(List.of("--checkpoint", checkpoints.saveDirectory().toString(),
                    Integer.toString(checkpoints.interval())));
        }
        if (checkpoints.resumeDirectory() != null) {
            arguments.addAll(List.of("--resume", checkpoints.resumeDirectory().toString()));
        }
        if (stop) {
            arguments.add("--stop-after-checkpoint");
        }
        if (rankEvents) {
            arguments.add("--rank-events");
        }
        var process = MpjProcess.run(environment, configuration.ranks(), configuration.timeout(), "GraphSimulation",
                arguments, configuration.outputLimits(), onOutput);
        if (MpjProcess.rankFailed(process.output())) {
            throw new MpjExecutionException(MpjExecutionException.Reason.RANK_FAILURE, "GraphSimulation", 0,
                    "Unverified MPJ graph: an MPJ rank reported an execution error.", null,
                    process.output(), process.outputStats());
        }
        return process;
    }

    private static int verifySnapshotReport(Configuration configuration, MpjGraphResult result, List<String> output) {
        String prefix = MpjGraphResult.STEP_VERIFICATION_PREFIX;
        List<String> rows = output.stream().filter(line -> line.startsWith(prefix)).toList();
        if (!configuration.verifySteps() && rows.isEmpty()) {
            return 0;
        }
        int expected = result.executedSteps() + 1;
        if (!configuration.verifySteps() || !rows.equals(List.of(prefix + expected))) {
            throw new IllegalArgumentException("Graph output disagrees with the requested step verification.");
        }
        return expected;
    }
}
