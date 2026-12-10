package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Measures equivalent, reference-verified graph runs using the local MPJ adapter. */
public final class GraphBenchmark {
    private static final String AMDAHL_FRACTION = "cybershield.amdahlSerialFraction";
    public record Configuration(MpjGraphExecution.Configuration execution, int warmups, int trials) {
        public Configuration {
            Objects.requireNonNull(execution, "execution");
            if (warmups < 0 || warmups > 10 || trials < 1 || trials > 20) {
                throw new IllegalArgumentException("Use 0 to 10 warmups and 1 to 20 measured launches.");
            }
        }
    }

    public record Summary(SocketBatchBenchmark.Timing sequential, SocketBatchBenchmark.Timing propagation,
            SocketBatchBenchmark.Timing process, double speedup, double efficiency, OptionalDouble karpFlatt) {
    }

    public record Report(Configuration configuration, List<MpjGraphExecution.Run> trials) {
        public Report {
            Objects.requireNonNull(configuration, "configuration");
            trials = List.copyOf(trials);
            if (trials.size() != configuration.trials()) {
                throw new IllegalArgumentException("Expected one verified result per measured trial.");
            }
            var expected = configuration.execution();
            var ids = new HashSet<UUID>();
            for (var trial : trials) {
                var result = trial.result();
                if (trial.executionId() == null || !ids.add(trial.executionId()) || trial.processElapsed() == null
                        || trial.processElapsed().isNegative()
                        || result == null || result.startingStep() != 0 || result.computers() != expected.computers()
                        || result.requestedSteps() != expected.steps() || result.scenario() != expected.scenario()
                        || result.exchange() != expected.exchange() || result.ranks().size() != expected.ranks()
                        || result.converge() != expected.converge()
                        || trial.verifiedSnapshots() != (expected.verifySteps() ? result.simulatedSteps() + 1 : 0)) {
                    throw new IllegalArgumentException("Trial identity, workload, or verification differs from the benchmark configuration.");
                }
            }
        }

        public Summary summarize() {
            var sequential = SocketBatchBenchmark.timing(trials.stream().mapToLong(
                    run -> run.result().sequentialNanos()).toArray());
            var propagation = SocketBatchBenchmark.timing(trials.stream().mapToLong(
                    run -> run.result().maxRankPropagationNanos()).toArray());
            var process = SocketBatchBenchmark.timing(trials.stream().mapToLong(
                    run -> run.processElapsed().toNanos()).toArray());
            double speedup = propagation.meanNanos() > 0 ? sequential.meanNanos() / propagation.meanNanos() : Double.NaN;
            int ranks = configuration.execution().ranks();
            return new Summary(sequential, propagation, process, speedup, speedup / ranks, karpFlatt(ranks, speedup));
        }

        public Path exportCsv(Path destination) throws IOException {
            Path target = destination.toAbsolutePath().normalize();
            if (target.getFileName() == null) {
                throw new IllegalArgumentException("The graph benchmark destination must name a file.");
            }
            Path parent = Files.createDirectories(target.getParent());
            Path temporary = Files.createTempFile(parent, ".cybershield-graph-", ".csv");
            try {
                writeCsv(temporary);
                return Files.move(temporary, target);
            } finally {
                Files.deleteIfExists(temporary);
            }
        }

        private void writeCsv(Path file) throws IOException {
            try (var writer = Files.newBufferedWriter(file)) {
                writer.write("trial,execution_id,physical_machines,ranks,computers,edges,boundary_edges,partition_sizes,"
                        + "requested_steps,simulated_steps,scenario,exchange,convergence,warmups,sequential_ns,"
                        + "max_rank_propagation_ns,process_ns,rank_propagation_ns,rank_compute_ns,rank_exchange_ns,"
                        + "rank_convergence_ns,application_payloads,application_payload_bytes,compromised,verified,"
                        + "rank_posting_ns,rank_waiting_ns,rank_mpi_calls_allgather_sendrecv_irecv_isend_waitall_convergence,"
                        + "runtime_transport_bytes,rank_computation_fraction,computation_occupancy,active_partition_fraction");
                writer.newLine();
                for (int index = 0; index < trials.size(); index++) {
                    var run = trials.get(index);
                    var result = run.result();
                    var ranks = result.ranks();
                    writer.write(String.format(Locale.ROOT,
                            "%d,%s,1,%d,%d,%d,%d,%s,%d,%d,%d,%s,%b,%d,%d,%d,%d,%s,%s,%s,%s,%d,%d,%d,true,%s,%s,%s",
                            index + 1, run.executionId(), ranks.size(), result.computers(), result.computers() - 1,
                            result.boundaryEdges(), joined(ranks, MpjGraphResult.Rank::computers),
                            result.requestedSteps(), result.simulatedSteps(), result.scenario(), result.exchange(),
                            result.converge(), configuration.warmups(), result.sequentialNanos(),
                            result.maxRankPropagationNanos(), run.processElapsed().toNanos(),
                            joined(ranks, MpjGraphResult.Rank::propagationNanos),
                            joined(ranks, MpjGraphResult.Rank::computationNanos),
                            joined(ranks, MpjGraphResult.Rank::exchangeNanos),
                            joined(ranks, MpjGraphResult.Rank::convergenceNanos),
                            ranks.stream().mapToLong(MpjGraphResult.Rank::sentPayloads).sum(),
                            ranks.stream().mapToLong(MpjGraphResult.Rank::payloadBytes).sum(), result.compromised(),
                            joined(ranks, MpjGraphResult.Rank::postingNanos), joined(ranks, MpjGraphResult.Rank::waitingNanos),
                            ranks.stream().map(rank -> rank.operations().map(operations -> operations.format(":"))
                                    .orElse("")).collect(Collectors.joining("|"))));
                    writer.write(",," + ranks.stream().map(rank -> formatFraction(rank.computationFraction()))
                            .collect(Collectors.joining("|")) + "," + formatFraction(result.computationOccupancy())
                            + "," + result.activePartitionFraction());
                    writer.newLine();
                }
            }
        }
    }

    private GraphBenchmark() {
    }

    public static Report run(Configuration configuration) throws IOException, InterruptedException {
        int warmups = configuration.warmups();
        int trials = configuration.trials();
        List<MpjGraphExecution.Run> measurements = new ArrayList<>(trials);
        for (int index = 0; index < warmups + trials; index++) {
            var run = MpjGraphExecution.run(configuration.execution(), line -> {});
            if (index >= warmups) {
                measurements.add(run);
            }
        }
        return new Report(configuration, measurements);
    }

    public static double amdahlSpeedup(int ranks, double serialFraction) {
        if (ranks < 1 || !Double.isFinite(serialFraction) || serialFraction < 0 || serialFraction > 1) {
            throw new IllegalArgumentException("Use a positive rank count and a serial fraction in [0, 1].");
        }
        return 1 / (serialFraction + (1 - serialFraction) / ranks);
    }

    public static OptionalDouble karpFlatt(int ranks, double speedup) {
        if (ranks <= 1 || !Double.isFinite(speedup) || speedup <= 0 || !Double.isFinite(1 / speedup)) {
            return OptionalDouble.empty();
        }
        double inverseRanks = 1.0 / ranks;
        double fraction = (1 / speedup - inverseRanks) / (1 - inverseRanks);
        return Double.isFinite(fraction) ? OptionalDouble.of(fraction) : OptionalDouble.empty();
    }

    private static String joined(List<MpjGraphResult.Rank> ranks, Function<MpjGraphResult.Rank, Number> value) {
        return ranks.stream().map(value).map(Object::toString).collect(Collectors.joining("|"));
    }

    private static String formatFraction(OptionalDouble value) {
        return value.isPresent() ? Double.toString(value.getAsDouble()) : "";
    }

    public static void main(String[] args) throws InterruptedException {
        if (args.length != 9) {
            System.err.println("Usage: java -cp out cybershield.GraphBenchmark classes csv ranks computers steps "
                    + "scenario {COLLECTIVE|BLOCKING|NONBLOCKING} warmups trials");
            System.err.println("Optional JVM property: -D" + AMDAHL_FRACTION + "=<fraction in [0,1]>");
            System.exit(2);
            return;
        }
        try {
            double serialFraction = Double.parseDouble(System.getProperty(AMDAHL_FRACTION, "0.10"));
            double amdahl = amdahlSpeedup(Integer.parseInt(args[2]), serialFraction);
            var environment = MpjBatchExecution.Environment.discover(Path.of(args[0]));
            var execution = new MpjGraphExecution.Configuration(environment, Integer.parseInt(args[2]),
                    Integer.parseInt(args[3]), Integer.parseInt(args[4]), Integer.parseInt(args[5]),
                    MpjGraphResult.Exchange.valueOf(args[6].toUpperCase(Locale.ROOT)), false, Duration.ofSeconds(30));
            var report = run(new Configuration(execution, Integer.parseInt(args[7]), Integer.parseInt(args[8])));
            Path csv = report.exportCsv(Path.of(args[1]));
            var summary = report.summarize();
            printTiming("Sequential steps", summary.sequential());
            printTiming("Maximum rank propagation", summary.propagation());
            printTiming("Process end-to-end", summary.process());
            System.out.printf(Locale.ROOT, "Speedup %.6fx, efficiency %.6f, Karp-Flatt %s%n",
                    summary.speedup(), summary.efficiency(),
                    summary.karpFlatt().isPresent() ? Double.toString(summary.karpFlatt().getAsDouble()) : "unavailable");
            System.out.printf(Locale.ROOT, "Amdahl modeled speedup %.6fx (assumed serial fraction %.6f)%n",
                    amdahl, serialFraction);
            System.out.println("Verified graph measurements saved to " + csv);
        } catch (IOException | IllegalArgumentException failure) {
            System.err.println("Graph benchmark failed: " + failure.getMessage());
            System.exit(1);
        }
    }

    private static void printTiming(String label, SocketBatchBenchmark.Timing timing) {
        System.out.printf(Locale.ROOT, "%s (ms) mean %.3f, median %.3f, min %.3f, max %.3f, SD %.3f%n",
                label, timing.meanNanos() / 1e6, timing.medianNanos() / 1e6, timing.minimumNanos() / 1e6,
                timing.maximumNanos() / 1e6, timing.populationDeviationNanos() / 1e6);
    }
}
