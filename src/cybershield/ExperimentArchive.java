package cybershield;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** Runs and archives validated local benchmarks without interpreting shell commands. */
public final class ExperimentArchive {
    private static final Duration MPJ_TIMEOUT = Duration.ofSeconds(30);
    private static final String ARCHIVED_MANIFEST = "manifest.tsv";

    public record Run(Path directory, int completed, int failed) {
    }

    public record Comparison(String caseName, double originalMeanNanos, double newMeanNanos) {
        public double ratio() {
            return originalMeanNanos > 0 ? newMeanNanos / originalMeanNanos : Double.NaN;
        }
    }

    private ExperimentArchive() {
    }

    public static Run run(Path project, Path classes, Path archive, ExperimentManifest manifest)
            throws IOException, InterruptedException {
        Path root = project.toRealPath();
        Path classDirectory = existingUnder(root, classes);
        Path archiveDirectory = existingUnder(root, archive);
        if (!Files.isDirectory(classDirectory) || !Files.isDirectory(archiveDirectory)) {
            throw new IOException("The classes and archive directories must already exist.");
        }
        Path directory = Files.createDirectory(archiveDirectory.resolve(manifest.id().toString()));
        manifest.write(directory.resolve(ARCHIVED_MANIFEST));
        var environment = ExperimentManifest.Environment.capture();
        Files.write(directory.resolve("execution.tsv"), List.of("schema\tCYBERSHIELD_EXECUTION_V1",
                "checkoutRevision\t" + revision(root), "startedUtc\t" + Instant.now(),
                "javaVersion\t" + environment.javaVersion(), "os\t" + environment.os(),
                "architecture\t" + environment.architecture(), "logicalProcessors\t" + environment.logicalProcessors(),
                "physicalMemoryBytes\t" + environment.physicalMemoryBytes(), "physicalMachines\t1"),
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        var commands = new ArrayList<String>();
        var journal = directory.resolve("outcomes.tsv");
        Files.writeString(journal, "case\tstatus\tdetail\n", StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        for (var entry : manifest.cases()) {
            Path csv = root.relativize(directory.resolve(csvName(entry)));
            var args = command(entry, root.relativize(classDirectory), csv);
            commands.add(entry.name() + "\t" + String.join("\t", args));
        }
        Files.write(directory.resolve("commands.tsv"), commands, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);

        int completed = 0;
        int failed = 0;
        for (var entry : manifest.cases()) {
            record(journal, entry, "STARTED", "");
            try {
                execute(entry, classDirectory, directory.resolve(csvName(entry)));
                record(journal, entry, "COMPLETED", csvName(entry));
                completed++;
            } catch (InterruptedException interrupted) {
                try {
                    record(journal, entry, "INTERRUPTED", "");
                } catch (IOException failure) {
                    interrupted.addSuppressed(failure);
                }
                throw interrupted;
            } catch (IOException | RuntimeException failure) {
                record(journal, entry, "FAILED", failure.getClass().getSimpleName());
                failed++;
            }
        }
        return new Run(directory, completed, failed);
    }

    private static void execute(ExperimentManifest.Case entry, Path classes, Path csv)
            throws IOException, InterruptedException {
        if (entry instanceof ExperimentManifest.Graph graph) {
            var environment = MpjBatchExecution.Environment.discover(classes);
            var execution = new MpjGraphExecution.Configuration(environment, graph.ranks(), graph.computers(),
                    graph.steps(), graph.scenario(), graph.exchange(), false, MPJ_TIMEOUT);
            GraphBenchmark.run(new GraphBenchmark.Configuration(execution, graph.warmups(), graph.trials()))
                    .exportCsv(csv);
        } else if (entry instanceof ExperimentManifest.Socket socket) {
            var endpoints = socket.workerPorts().stream().map(port -> new InetSocketAddress("127.0.0.1", port)).toList();
            var request = new DistributedBatch.Request(DistributedBatch.chainWorkload(socket.computers(),
                    socket.steps(), socket.tasks()), endpoints,
                    new DistributedBatch.Options(5000, 10000, 0, socket.connectionBatchSize(), socket.protocol()));
            SocketBatchBenchmark.run(new SocketBatchBenchmark.Configuration(request, socket.scheduling(),
                    socket.warmups(), socket.trials())).exportCsv(csv);
        }
    }

    private static List<String> command(ExperimentManifest.Case entry, Path classes, Path csv) {
        var arguments = new ArrayList<>(List.of("java"));
        if (entry instanceof ExperimentManifest.Graph graph) {
            append(arguments, "-cp", classes, "cybershield.GraphBenchmark", classes, csv, graph.ranks(),
                    graph.computers(), graph.steps(), graph.scenario(), graph.exchange(), graph.warmups(), graph.trials());
        } else if (entry instanceof ExperimentManifest.Socket socket) {
            append(arguments, "-Dcybershield.connectionBatchSize=" + socket.connectionBatchSize(),
                    "-Dcybershield.workerProtocol=" + socket.protocol(), "-cp", classes, "cybershield.SocketBenchmark",
                    socket.computers(), socket.steps(), socket.tasks(), socket.warmups(), socket.trials(),
                    socket.scheduling(), csv);
            for (int port : socket.workerPorts()) {
                append(arguments, "127.0.0.1", port);
            }
        }
        return List.copyOf(arguments);
    }

    private static void append(List<String> values, Object... extra) {
        Arrays.stream(extra).map(String::valueOf).forEach(values::add);
    }

    private static void record(Path journal, ExperimentManifest.Case entry, String status, String detail)
            throws IOException {
        Files.writeString(journal, entry.name() + "\t" + status + "\t" + detail + "\n", StandardOpenOption.APPEND);
    }

    public static List<Comparison> compare(Path project, Path original, Path newer) throws IOException {
        Path root = project.toRealPath();
        Path first = existingUnder(root, original);
        Path second = existingUnder(root, newer);
        var originalManifest = ExperimentManifest.read(first.resolve(ARCHIVED_MANIFEST));
        var newManifest = ExperimentManifest.read(second.resolve(ARCHIVED_MANIFEST));
        if (!originalManifest.cases().equals(newManifest.cases())) {
            throw new IOException("Archives contain different ordered cases.");
        }
        List<Comparison> comparisons = new ArrayList<>();
        for (var entry : originalManifest.cases()) {
            boolean graph = entry instanceof ExperimentManifest.Graph;
            String field = graph ? "max_rank_propagation_ns" : "distributed_end_to_end_ns";
            int trials = switch (entry) {
                case ExperimentManifest.Graph value -> value.trials();
                case ExperimentManifest.Socket value -> value.trials();
            };
            String csv = csvName(entry);
            comparisons.add(new Comparison(entry.name(), mean(first.resolve(csv), field, trials, entry),
                    mean(second.resolve(csv), field, trials, entry)));
        }
        return List.copyOf(comparisons);
    }

    private static double mean(Path csv, String field, int expectedTrials, ExperimentManifest.Case entry)
            throws IOException {
        if (!Files.isRegularFile(csv, LinkOption.NOFOLLOW_LINKS) || Files.size(csv) > 65_536) {
            throw new IOException("Missing or oversized completed-case CSV: " + csv.getFileName());
        }
        var lines = Files.readAllLines(csv);
        if (lines.size() != expectedTrials + 1) {
            throw new IOException("Archive CSV trial count does not match the manifest.");
        }
        var header = List.of(lines.getFirst().split(",", -1));
        int index = header.indexOf(field);
        if (index < 0) {
            throw new IOException("Archive CSV schema does not match the benchmark.");
        }
        double sum = 0;
        for (String line : lines.subList(1, lines.size())) {
            var columns = line.split(",", -1);
            if (columns.length != header.size()) {
                throw new IOException("Archive has an invalid or unverified measurement.");
            }
            if (entry instanceof ExperimentManifest.Graph graph) {
                validateGraphRow(header, columns, graph);
            } else if (entry instanceof ExperimentManifest.Socket socket) {
                validateSocketRow(header, columns, socket);
            }
            try {
                long nanos = Long.parseLong(columns[index]);
                if (nanos < 0) {
                    throw new NumberFormatException("Negative benchmark duration.");
                }
                sum += nanos;
            } catch (NumberFormatException failure) {
                throw new IOException("Invalid archived duration.", failure);
            }
        }
        return sum / expectedTrials;
    }

    private static void validateGraphRow(List<String> header, String[] row, ExperimentManifest.Graph graph)
            throws IOException {
        requireField(header, row, "verified", true);
        requireField(header, row, "physical_machines", 1);
        requireField(header, row, "ranks", graph.ranks());
        requireField(header, row, "computers", graph.computers());
        requireField(header, row, "requested_steps", graph.steps());
        requireField(header, row, "simulated_steps", graph.steps());
        requireField(header, row, "scenario", graph.scenario());
        requireField(header, row, "exchange", graph.exchange());
        requireField(header, row, "convergence", false);
        requireField(header, row, "warmups", graph.warmups());
        int active = Math.min(graph.computers(), graph.ranks());
        requireField(header, row, "edges", graph.computers() - 1);
        requireField(header, row, "boundary_edges", active - 1);
        var sizes = new java.util.StringJoiner("|");
        for (int rank = 0; rank < graph.ranks(); rank++) {
            sizes.add(Integer.toString(graph.computers() / graph.ranks()
                    + (rank < graph.computers() % graph.ranks() ? 1 : 0)));
        }
        requireField(header, row, "partition_sizes", sizes);
        var task = new DistributedBatch.Task(graph.computers(), graph.steps(), graph.scenario());
        requireField(header, row, "compromised", task.expectedTotal());
    }

    private static void validateSocketRow(List<String> header, String[] row, ExperimentManifest.Socket socket)
            throws IOException {
        var tasks = DistributedBatch.chainWorkload(socket.computers(), socket.steps(), socket.tasks());
        requireField(header, row, "workload_computers_steps_scenario", SocketBatchBenchmark.describeWorkload(tasks));
        requireField(header, row, "task_count", socket.tasks());
        requireField(header, row, "scheduling", socket.scheduling());
        requireField(header, row, "workers", socket.workerPorts().size());
        requireField(header, row, "warmups", socket.warmups());
        requireField(header, row, "connection_batch_size", socket.connectionBatchSize());
        // The original CSV schema did not record the protocol or worker ports.
        if (header.contains("worker_protocol") || header.contains("worker_ports")) {
            requireField(header, row, "worker_protocol", socket.protocol());
            requireField(header, row, "worker_ports", SocketBatchBenchmark.describePorts(socket.workerPorts()));
        }
    }

    private static void requireField(List<String> header, String[] row, String field, Object expected)
            throws IOException {
        int position = header.indexOf(field);
        if (position < 0 || !row[position].equals(expected.toString())) {
            throw new IOException("Archive CSV field " + field + " does not match the manifest.");
        }
    }

    private static String csvName(ExperimentManifest.Case entry) {
        return "case-" + entry.name() + ".csv";
    }

    private static Path relativeUnder(Path root, Path relative) {
        Path result = root.resolve(relative).normalize();
        if (relative.isAbsolute() || result.equals(root) || !result.startsWith(root)
                || relative.toString().chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("Use a project-relative path inside the workspace.");
        }
        return result;
    }

    private static Path existingUnder(Path root, Path relative) throws IOException {
        Path result = relativeUnder(root, relative).toRealPath();
        if (!result.startsWith(root) || result.equals(root)) {
            throw new IllegalArgumentException("Project path resolves outside the workspace.");
        }
        return result;
    }

    private static String revision(Path root) throws InterruptedException {
        Process git = null;
        try {
            git = new ProcessBuilder("git", "rev-parse", "--verify", "HEAD")
                    .directory(root.toFile()).redirectError(ProcessBuilder.Redirect.DISCARD).start();
            if (git.waitFor(2, TimeUnit.SECONDS) && git.exitValue() == 0) {
                String output = new String(git.getInputStream().readNBytes(100), java.nio.charset.StandardCharsets.UTF_8)
                        .trim();
                if (output.matches("[a-f0-9]{40}|[a-f0-9]{64}")) {
                    return output;
                }
            }
        } catch (IOException ignored) {
            // Source metadata is optional in exported source trees.
        } finally {
            if (git != null && git.isAlive()) {
                git.destroyForcibly();
            }
        }
        return "unknown";
    }

    public static void main(String[] args) throws InterruptedException {
        try {
            Path root = Path.of("").toRealPath();
            if (args.length == 10 && "create-graph".equals(args[0])) {
                var graph = new ExperimentManifest.Graph(args[2], Integer.parseInt(args[4]), Integer.parseInt(args[5]),
                        Integer.parseInt(args[6]), Integer.parseInt(args[3]),
                        MpjGraphResult.Exchange.valueOf(args[7].toUpperCase(Locale.ROOT)),
                        Integer.parseInt(args[8]), Integer.parseInt(args[9]));
                var target = relativeUnder(root, Path.of(args[1]));
                if (!target.getParent().toRealPath().startsWith(root)) {
                    throw new IllegalArgumentException("Manifest parent resolves outside the workspace.");
                }
                ExperimentManifest.capture(revision(root), List.of(graph)).write(target);
                System.out.println("Manifest saved to " + target);
            } else if (args.length == 4 && ("run".equals(args[0]) || "replay".equals(args[0]))) {
                var manifest = ExperimentManifest.read(existingUnder(root, Path.of(args[1])));
                if ("replay".equals(args[0])) {
                    manifest = manifest.replay(revision(root));
                }
                var result = run(root, Path.of(args[2]), Path.of(args[3]), manifest);
                System.out.printf("Archive %s, completed %d, failed %d%n", result.directory(),
                        result.completed(), result.failed());
                if (result.failed() > 0) {
                    System.exit(1);
                }
            } else if (args.length == 3 && "compare".equals(args[0])) {
                for (var comparison : compare(root, Path.of(args[1]), Path.of(args[2]))) {
                    System.out.printf(Locale.ROOT, "%s %.0f ns to %.0f ns, ratio %.4f%n", comparison.caseName(),
                            comparison.originalMeanNanos(), comparison.newMeanNanos(), comparison.ratio());
                }
            } else {
                System.err.println("Usage: ExperimentArchive create-graph manifest name ranks computers steps scenario "
                        + "exchange warmups trials | {run|replay} manifest classes archive-dir | compare original newer");
                System.exit(2);
            }
        } catch (IOException | IllegalArgumentException failure) {
            System.err.println("Experiment archive failed: " + failure.getMessage());
            System.exit(1);
        }
    }
}
