package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class MpjGraphExecutionChecks {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception {
        var environment = MpjBatchExecution.Environment.discover(Path.of(args[0]));
        var config = new MpjGraphExecution.Configuration(environment, 5, 3, 10, 0,
                MpjGraphResult.Exchange.NONBLOCKING, true, true, Duration.ofSeconds(30));
        var streamed = new ArrayList<String>();
        var run = MpjGraphExecution.run(config, streamed::add);
        check(streamed.equals(run.output()) && run.processElapsed().toNanos() > 0, "Graph output or timing lost");
        var result = run.result();
        check(result.compromised() == 3 && result.simulatedSteps() == 3 && result.boundaryEdges() == 2,
                "Incorrect graph result or convergence");
        check(run.verifiedSnapshots() == 4 && run.output().contains("Verified graph snapshots: 4"),
                "The adapter did not verify the requested snapshot count");
        check(result.ranks().stream().map(MpjGraphResult.Rank::computers).toList().equals(List.of(1, 1, 1, 0, 0)),
                "Incorrect rank partitions");
        check(result.ranks().stream().mapToLong(MpjGraphResult.Rank::sentPayloads).sum() == 12
                && result.ranks().stream().mapToLong(MpjGraphResult.Rank::payloadBytes).sum() == 96
                && result.ranks().getLast().exchangeNanos() == 0, "Incorrect neighbour accounting");
        check(result.ranks().getFirst().postingNanos() > 0 && result.ranks().getFirst().waitingNanos() > 0
                && result.ranks().stream().allMatch(rank -> rank.postingNanos() + rank.waitingNanos() == rank.exchangeNanos()),
                "Non-blocking exchange did not separate posting and completion waits");
        check(result.ranks().get(1).operations().orElseThrow().equals(new MpjGraphResult.Operations(0, 0, 6, 6, 3, 3))
                && result.ranks().getLast().operations().orElseThrow().equals(new MpjGraphResult.Operations(0, 0, 0, 0, 0, 3)),
                "MPI calls did not account separately for active and idle ranks");
        List<String> protocolLines = new ArrayList<>(List.of(result.protocolLine(), MpjGraphResult.VERIFIED));
        result.ranks().forEach(rank -> protocolLines.add(rank.protocolLine()));
        check(MpjGraphResult.parse(protocolLines).equals(result), "Graph contract did not round trip");
        verifyProtocolVersions(protocolLines);
        protocolLines.set(protocolLines.size() - 1, result.ranks().getFirst().protocolLine());
        try {
            MpjGraphResult.parse(protocolLines);
            throw new AssertionError("Duplicate graph rank accepted");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("partition"), "Wrong graph rank validation error");
        }
        var shortDeadline = new MpjGraphExecution.Configuration(environment, 5, 3, 10, 0,
                MpjGraphResult.Exchange.BLOCKING, false, Duration.ofNanos(1));
        try {
            MpjGraphExecution.run(shortDeadline, line -> {});
            throw new AssertionError("MPJ graph did not honor process timeout");
        } catch (IOException expected) {
            check(expected.getMessage().contains("timeout"), "Wrong graph timeout error");
        }
        verifyBenchmark(config, run);
        verifyCheckpointAdapter(config);
        verifyRankProgress(environment);
        verifyRankEventValidation(environment);
        verifyStandaloneGraphClasses(environment);
        var essentialsOnly = new MpjGraphExecution.Configuration(environment, 3, 8, 7, 2,
                MpjGraphResult.Exchange.BLOCKING, false, true, Duration.ofSeconds(30), new MpjOutputLimits(0, 0, 256));
        var compact = MpjGraphExecution.run(essentialsOnly, line -> {});
        check(compact.result().compromised() == 4 && compact.verifiedSnapshots() == 8
                && compact.outputStats().droppedLines() > 0 && compact.output().stream().allMatch(MpjGraphResult::requiredOutput),
                "Low retention evicted a required graph result");
        System.out.println("PASS: Verified MPJ graph adapter, per-rank contract, idle ranks and deadline");
    }

    private static void verifyStandaloneGraphClasses(MpjBatchExecution.Environment original) throws Exception {
        Path classes = Files.createTempDirectory(original.classes().getParent(), "graph-only-classes-");
        try (var paths = Files.walk(original.classes())) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                String name = file.getFileName().toString();
                if (name.endsWith(".class") && !name.startsWith("BatchSimulation") && !name.startsWith("MpjBatchResult")) {
                    Path target = classes.resolve(original.classes().relativize(file));
                    Files.createDirectories(target.getParent());
                    Files.copy(file, target);
                }
            }
        }
        var environment = new MpjBatchExecution.Environment(original.mpjHome(), classes);
        var graph = new MpjGraphExecution.Configuration(environment, 3, 5, 3, 0,
                MpjGraphResult.Exchange.BLOCKING, false, Duration.ofSeconds(30));
        check(MpjGraphExecution.run(graph, line -> {}).result().compromised() == 4,
                "Graph adapter depended on omitted batch entry points");
        var batch = new MpjBatchExecution.Configuration(environment, 3, 5, 3, 1, false, Duration.ofSeconds(30));
        try {
            MpjBatchExecution.run(batch, line -> {});
            throw new AssertionError("Batch adapter did not validate its own files");
        } catch (IOException expected) {
            check(expected.getMessage().contains("BatchSimulation"), "Wrong batch deployment diagnostic");
        }
    }

    private static void verifyProtocolVersions(List<String> lines) {
        var output = new ArrayList<>(lines);
        output.add(MpjGraphResult.VERIFIED);
        check(rejectsInvalidArgument(() -> MpjGraphResult.parse(output)), "Duplicate verification marker accepted");
        output.set(output.size() - 1, "CS_GRAPH_RANK_V4");
        check(MpjGraphResult.requiredOutput(output.getLast()) && rejectsInvalidArgument(() -> MpjGraphResult.parse(output)),
                "Unsupported rank version could be hidden among the diagnostics");
        output.removeLast();
        output.set(0, lines.getFirst().replaceFirst(" 3 ", " +3 "));
        check(rejectsInvalidArgument(() -> MpjGraphResult.parse(output)), "Noncanonical graph number accepted");
        output.set(0, lines.getFirst());
        String[] firstRank = output.get(2).split(" ");
        firstRank[5] = firstRank[4];
        firstRank[6] = "1";
        output.set(2, String.join(" ", firstRank));
        check(rejectsInvalidArgument(() -> MpjGraphResult.parse(output)), "Overlapping exclusive timing accepted");
        output.set(2, olderRankLine(lines.get(2), 2));
        check(rejectsInvalidArgument(() -> MpjGraphResult.parse(output)), "Mixed rank schema versions accepted");
        for (int version : new int[] {1, 2}) {
            for (int index = 2; index < lines.size(); index++) {
                output.set(index, olderRankLine(lines.get(index), version));
            }
            check(MpjGraphResult.parse(output).ranks().stream().allMatch(rank -> rank.operations().isEmpty()),
                    "Historical rank row failed validation");
        }
    }

    private static String olderRankLine(String line, int version) {
        String[] fields = java.util.Arrays.copyOf(line.split(" "), version == 1 ? 10 : 12);
        fields[0] = "CS_GRAPH_RANK_V" + version;
        return String.join(" ", fields);
    }

    private static void verifyRankEventValidation(MpjBatchExecution.Environment environment) throws Exception {
        var configuration = new MpjGraphExecution.Configuration(environment, 5, 3, 2, 0,
                MpjGraphResult.Exchange.NONBLOCKING, false, Duration.ofSeconds(30));
        var run = MpjGraphExecution.runWithRankProgress(configuration, new MpjGraphExecution.Checkpoints(null, 0, null),
                line -> {}, event -> {});
        check(run.rankEvents().stream().filter(event -> event.rank() == 4).map(MpjRankEvent::phase).toList()
                .equals(List.of(MpjRankEvent.Phase.STARTED, MpjRankEvent.Phase.COMPLETED)),
                "Idle rank did not publish its full lifecycle");
        check(rejectsInvalidArgument(() -> MpjRankEvent.parse("CS_GRAPH_EVENT_V1 1 PROGRESS"))
                && rejectsInvalidArgument(() -> MpjRankEvent.parse("CS_GRAPH_EVENT_V2 1 STARTED 0"))
                && rejectsInvalidArgument(() -> MpjRankEvent.parse("CS_GRAPH_EVENT_V1 01 STARTED 0")),
                "Malformed rank event was accepted");
        check(rejectsInvalidArgument(() -> MpjRankEvent.verifyCompleted(run.rankEvents().subList(0, 9), 5, 0, 2, false)),
                "Incomplete rank event stream was accepted");
        var start = new MpjRankEvent(0, MpjRankEvent.Phase.STARTED, 0);
        var progress = new MpjRankEvent(0, MpjRankEvent.Phase.PROGRESS, 100);
        var end = new MpjRankEvent(0, MpjRankEvent.Phase.COMPLETED, 200);
        check(rejectsInvalidArgument(() -> MpjRankEvent.verifyCompleted(List.of(start, progress, progress, end),
                1, 0, 200, false)), "Duplicate rank progress was accepted");
    }

    private static boolean rejectsInvalidArgument(Runnable test) {
        try {
            test.run();
            return false;
        } catch (IllegalArgumentException expected) {
            return true;
        }
    }

    private static void verifyRankProgress(MpjBatchExecution.Environment environment) throws Exception {
        var configuration = new MpjGraphExecution.Configuration(environment, 3, 11, 120, 0,
                MpjGraphResult.Exchange.NONBLOCKING, false, false, Duration.ofSeconds(30),
                new MpjOutputLimits(0, 0, 256));
        var observed = new ArrayList<MpjRankEvent>();
        var run = MpjGraphExecution.runWithRankProgress(configuration, new MpjGraphExecution.Checkpoints(null, 0, null),
                line -> {}, observed::add);
        check(run.result().compromised() == 11 && run.rankEvents().equals(observed)
                && observed.stream().filter(event -> event.phase() == MpjRankEvent.Phase.PROGRESS).count() == 3,
                "Live typed rank callbacks disagreed with retained records");
        check(run.rankEventsFor(2).size() == 3 && run.rankEventsFor(3).isEmpty(), "Rank filter returned unrelated records");
        Path directory = Files.createTempDirectory("cybershield-rank-events-");
        Path csv = directory.resolve("rank-events.csv");
        try {
            run.exportRankEventsCsv(csv);
            var lines = Files.readAllLines(csv);
            check(lines.getFirst().equals("executionId,sequence,rank,phase,completedSteps,schemaVersion")
                    && lines.size() == observed.size() + 1
                    && lines.get(1).startsWith(run.executionId().toString() + ",1,")
                    && lines.getLast().endsWith(",1"), "Rank diagnostic CSV has incorrect identity or schema");
            try {
                run.exportRankEventsCsv(csv);
                throw new AssertionError("Rank CSV export replaced existing evidence");
            } catch (java.nio.file.FileAlreadyExistsException expected) {
                check(Files.readAllLines(csv).equals(lines), "Duplicate rank export changed evidence");
            }
        } finally {
            Files.deleteIfExists(csv);
            Files.delete(directory);
        }
    }

    private static void verifyCheckpointAdapter(MpjGraphExecution.Configuration config) throws Exception {
        Path directory = Files.createTempDirectory("cybershield-graph-adapter-checkpoint-");
        try {
            var save = new MpjGraphExecution.Checkpoints(directory, 1, null);
            var stopped = MpjGraphExecution.saveAndStop(config, save, line -> {});
            check(stopped.snapshot().completedSteps() == 1 && stopped.file().equals(directory.resolve(GraphCheckpoint.FILE_NAME)),
                    "Graph adapter did not return the persisted stop state");
            var restart = new MpjGraphExecution.Checkpoints(null, 0, directory);
            var resumed = MpjGraphExecution.run(config, restart, line -> {});
            check(resumed.result().startingStep() == 1 && resumed.result().simulatedSteps() == 3
                    && resumed.verifiedSnapshots() == 3 && resumed.result().compromised() == 3,
                    "Graph adapter lost restart progress or final verification");
        } finally {
            Files.deleteIfExists(directory.resolve(GraphCheckpoint.FILE_NAME));
            Files.deleteIfExists(directory.resolve(GraphCheckpoint.FILE_NAME + ".lock"));
            Files.delete(directory);
        }
    }

    private static void verifyBenchmark(MpjGraphExecution.Configuration config, MpjGraphExecution.Run run)
            throws IOException {
        check(GraphBenchmark.amdahlSpeedup(4, 0) == 4 && GraphBenchmark.amdahlSpeedup(4, 1) == 1
                && Math.abs(GraphBenchmark.amdahlSpeedup(4, 0.25) - 16.0 / 7) < 1e-12, "Incorrect Amdahl ratio");
        check(rejectsInvalidArgument(() -> GraphBenchmark.amdahlSpeedup(0, 0.25))
                && rejectsInvalidArgument(() -> GraphBenchmark.amdahlSpeedup(4, Double.POSITIVE_INFINITY))
                && rejectsInvalidArgument(() -> GraphBenchmark.amdahlSpeedup(4, -0.01))
                && rejectsInvalidArgument(() -> GraphBenchmark.amdahlSpeedup(4, 1.01)), "Amdahl accepted invalid inputs");
        check(GraphBenchmark.karpFlatt(1, 1).isEmpty() && GraphBenchmark.karpFlatt(4, 0).isEmpty()
                && GraphBenchmark.karpFlatt(4, Double.NaN).isEmpty()
                && Math.abs(GraphBenchmark.karpFlatt(4, 2).orElseThrow() - 1.0 / 3) < 1e-12,
                "Incorrect Karp-Flatt ratio or zero/one boundary");
        check(GraphBenchmark.karpFlatt(4, 0.5).orElseThrow() > 1
                && GraphBenchmark.karpFlatt(4, 8).orElseThrow() < 0
                && GraphBenchmark.karpFlatt(4, Double.MIN_VALUE).isEmpty(), "Karp-Flatt clamped or overflowed");
        var benchmark = new GraphBenchmark.Report(new GraphBenchmark.Configuration(config, 0, 1), List.of(run));
        check(rejectsInvalidArgument(() -> new GraphBenchmark.Report(new GraphBenchmark.Configuration(config, 0, 2), List.of(run, run))), "Benchmark accepted duplicate execution IDs");
        var mismatched = new MpjGraphExecution.Configuration(config.environment(), config.ranks(), config.computers(),
                config.steps(), config.scenario(), MpjGraphResult.Exchange.BLOCKING, config.converge(), config.timeout());
        check(rejectsInvalidArgument(() -> new GraphBenchmark.Report(new GraphBenchmark.Configuration(mismatched, 0, 1), List.of(run))), "Benchmark accepted mismatched exchange strategy");
        check(benchmark.summarize().propagation().meanNanos() == run.result().maxRankPropagationNanos(),
                "Incorrect single-trial summary");
        Path directory = Files.createTempDirectory("cybershield-graph-export-");
        Path csv = directory.resolve("graph.csv");
        try {
            benchmark.exportCsv(csv);
            List<String> rows = Files.readAllLines(csv);
            check(rows.size() == 2 && rows.getLast().contains("1|1|1|0|0") && rows.getLast().contains(",12,96,3,true,")
                            && rows.getFirst().contains("rank_posting_ns,rank_waiting_ns,rank_mpi_calls_")
                            && rows.getLast().contains("0:0:6:6:3:3")
                            && rows.getFirst().contains(",runtime_transport_bytes,rank_computation_fraction,")
                            && rows.getLast().endsWith(",0.6"),
                    "CSV lost correctly verified measurements");
            var rank = new MpjGraphResult.Rank(0, 3, 0, 10, 4, 0, 0, 0, 0);
            var synthetic = new MpjGraphResult(3, 0, 0, MpjGraphResult.Exchange.NONBLOCKING, false, 0,
                    new DistributedBatch.Task(3, 0, 0).expectedTotal(), 0, 10, List.of(rank));
            var idle = new MpjGraphResult.Rank(1, 0, 0, 0, 0, 0, 0, 0, 0);
            check(rank.computationFraction().orElseThrow() == 0.4 && synthetic.computationOccupancy().orElseThrow() == 0.4
                            && run.result().activePartitionFraction() == 0.6 && idle.computationFraction().isEmpty(),
                    "Rank utilization did not preserve denominators or handle a zero duration");
            try {
                benchmark.exportCsv(csv);
                throw new AssertionError("Graph benchmark overwrote existing measurements");
            } catch (java.nio.file.FileAlreadyExistsException expected) {
                check(Files.readAllLines(csv).equals(rows), "Second export changed existing data");
            }
        } finally {
            Files.deleteIfExists(csv);
            Files.delete(directory);
        }
    }
}
