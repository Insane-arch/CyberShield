package cybershield;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/** Runs and archives validated local benchmarks without interpreting shell commands. */
public final class ExperimentArchive {
    private static final Duration MPJ_TIMEOUT = Duration.ofSeconds(30);
    static final String ARCHIVED_MANIFEST = "manifest.tsv";
    static final String JOURNAL = "outcomes.tsv";
    static final String COMMANDS = "commands.tsv";
    private static final String JOURNAL_HEADER = "case\tstatus\tdetail";

    public record Run(Path directory, int completed, int failed) {
    }

    public enum CaseStatus { PENDING, COMPLETED, FAILED, INTERRUPTED }

    public record CaseOutcome(String name, CaseStatus status, String detail) {
    }

    public record JournalInspection(List<CaseOutcome> cases, boolean discardedPartialRecord) {
        public JournalInspection {
            cases = List.copyOf(cases);
        }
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
        var environment = ExperimentManifest.Environment.capture();
        var metadata = new ArrayList<>(List.of(ExperimentEvidence.CURRENT_EXECUTION_SCHEMA, "startedUtc\t" + Instant.now(),
                "javaVersion\t" + environment.javaVersion(), "os\t" + environment.os(),
                "architecture\t" + environment.architecture(), "logicalProcessors\t" + environment.logicalProcessors(),
                "physicalMemoryBytes\t" + environment.physicalMemoryBytes(), "physicalMachines\t1"));
        metadata.addAll(ExperimentProvenance.capture(root, classDirectory,
                manifest.cases().stream().anyMatch(ExperimentManifest.Graph.class::isInstance)));
        Path directory = Files.createDirectory(archiveDirectory.resolve(manifest.id().toString()));
        manifest.write(directory.resolve(ARCHIVED_MANIFEST));
        Files.write(directory.resolve(ExperimentEvidence.EXECUTION), metadata,
                StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        var commands = new ArrayList<String>();
        var journal = directory.resolve(JOURNAL);
        Files.writeString(journal, JOURNAL_HEADER + "\n", StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        for (var entry : manifest.cases()) {
            Path csv = root.relativize(directory.resolve(csvName(entry)));
            var args = command(entry, root.relativize(classDirectory), csv);
            commands.add(entry.name() + "\t" + String.join("\t", args));
        }
        Files.write(directory.resolve(COMMANDS), commands, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);

        int completed = 0;
        int failed = 0;
        for (var entry : manifest.cases()) {
            record(journal, entry, "STARTED", "");
            try {
                execute(entry, classDirectory, directory.resolve(csvName(entry)));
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
                continue;
            }
            record(journal, entry, "COMPLETED", csvName(entry));
            completed++;
        }
        if (failed == 0) {
            new ExperimentEvidence(directory).publish(manifest);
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
        var row = StandardCharsets.UTF_8.encode(entry.name() + "\t" + status + "\t" + detail + "\n");
        try (var channel = FileChannel.open(journal, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            while (row.hasRemaining()) {
                channel.write(row);
            }
            channel.force(false);
        }
    }

    /** Recovers the recorded case states without modifying the original run directory. */
    public static JournalInspection inspect(Path project, Path runDirectory) throws IOException {
        Path directory = existingUnder(project.toRealPath(), runDirectory);
        var archive = new ExperimentEvidence(directory);
        var manifest = ExperimentManifest.parse(archive.text(ARCHIVED_MANIFEST));
        String journal = Files.notExists(directory.resolve(JOURNAL), LinkOption.NOFOLLOW_LINKS) ? "" : archive.text(JOURNAL);
        return inspectJournal(journal, manifest);
    }

    public static List<Comparison> compare(Path project, Path original, Path newer) throws IOException {
        Path root = project.toRealPath();
        var first = new ExperimentEvidence(existingUnder(root, original));
        var second = new ExperimentEvidence(existingUnder(root, newer));
        var originalManifest = ExperimentManifest.parse(first.text(ARCHIVED_MANIFEST));
        var newManifest = ExperimentManifest.parse(second.text(ARCHIVED_MANIFEST));
        var originalCases = originalManifest.cases();
        var newCases = newManifest.cases();
        if (originalCases.size() != newCases.size()) {
            throw new IOException("Archives contain different ordered cases: expected " + originalCases.size()
                    + " entries, found " + newCases.size() + ".");
        }
        for (int index = 0; index < originalCases.size(); index++) {
            String field = incompatibleField(originalCases.get(index), newCases.get(index));
            if (field != null) {
                throw new IOException("Archives contain different ordered cases at position " + (index + 1)
                        + " (" + originalCases.get(index).name() + "): field " + field + " differs.");
            }
        }
        requireCompletedJournal(first, originalManifest);
        requireCompletedJournal(second, newManifest);
        List<Comparison> comparisons = new ArrayList<>();
        for (int index = 0; index < originalCases.size(); index++) {
            var entry = originalCases.get(index);
            var newEntry = newCases.get(index);
            comparisons.add(new Comparison(entry.name(), compareCase(first, entry, "original"),
                    compareCase(second, newEntry, "newer")));
        }
        first.verify(originalManifest);
        second.verify(newManifest);
        return List.copyOf(comparisons);
    }

    static String incompatibleField(ExperimentManifest.Case original, ExperimentManifest.Case newer) {
        if (!original.name().equals(newer.name())) {
            return "case_name";
        }
        if (original.getClass() != newer.getClass()) {
            return "backend";
        }
        if (original instanceof ExperimentManifest.Graph first && newer instanceof ExperimentManifest.Graph second) {
            if (first.scenario() != second.scenario()) {
                return "scenario";
            }
        } else if (original instanceof ExperimentManifest.Socket first && newer instanceof ExperimentManifest.Socket second
                && first.tasks() != second.tasks()) {
            return "tasks";
        }
        if (original.computers() != newer.computers()) {
            return "computers";
        }
        if (original.steps() != newer.steps()) {
            return "steps";
        }
        if (original.warmups() != newer.warmups()) {
            return "warmups";
        }
        return original.trials() == newer.trials() ? null : "trials";
    }

    private static double compareCase(ExperimentEvidence archive, ExperimentManifest.Case entry, String side)
            throws IOException {
        String file = csvName(entry);
        try {
            return mean(archive.lines(file), entry);
        } catch (IOException failure) {
            throw new IOException("Cannot compare " + side + " " + file + ": " + failure.getMessage(), failure);
        }
    }

    private static void requireCompletedJournal(ExperimentEvidence archive, ExperimentManifest manifest)
            throws IOException {
        var inspection = inspectJournal(archive.text(JOURNAL), manifest);
        for (var outcome : inspection.cases()) {
            if (outcome.status() != CaseStatus.COMPLETED) {
                throw new IOException("Archive has no valid successful completion for case " + outcome.name() + ".");
            }
        }
        if (inspection.discardedPartialRecord()) {
            throw new IOException("Archive outcomes journal has a partial terminal record.");
        }
    }

    private static JournalInspection inspectJournal(String journal, ExperimentManifest manifest) throws IOException {
        int lastNewline = journal.lastIndexOf('\n');
        boolean partial = lastNewline + 1 != journal.length();
        List<String> lines = journal.substring(0, lastNewline + 1).lines().toList();
        if (!lines.isEmpty() && !JOURNAL_HEADER.equals(lines.getFirst())) {
            throw new IOException("Archive has an invalid outcomes journal header.");
        }
        var outcomes = new ArrayList<CaseOutcome>();
        int index = Math.min(1, lines.size());
        boolean interrupted = false;
        for (var entry : manifest.cases()) {
            if (interrupted || index == lines.size()) {
                outcomes.add(new CaseOutcome(entry.name(), CaseStatus.PENDING, ""));
                continue;
            }
            String prefix = entry.name() + "\t";
            if (!lines.get(index++).equals(prefix + "STARTED\t")) {
                throw new IOException("Archive has no valid successful completion for case " + entry.name() + ".");
            }
            if (index == lines.size()) {
                outcomes.add(new CaseOutcome(entry.name(), CaseStatus.INTERRUPTED, "Terminal record missing"));
                interrupted = true;
                continue;
            }
            String terminal = lines.get(index++);
            if (terminal.equals(prefix + "COMPLETED\t" + csvName(entry))) {
                outcomes.add(new CaseOutcome(entry.name(), CaseStatus.COMPLETED, csvName(entry)));
            } else if (terminal.equals(prefix + "INTERRUPTED\t")) {
                outcomes.add(new CaseOutcome(entry.name(), CaseStatus.INTERRUPTED, ""));
                interrupted = true;
            } else if (terminal.startsWith(prefix + "FAILED\t")
                    && terminal.substring(prefix.length() + 7).matches("[A-Za-z_$][A-Za-z0-9_$]{0,99}")) {
                outcomes.add(new CaseOutcome(entry.name(), CaseStatus.FAILED, terminal.substring(prefix.length() + 7)));
            } else {
                throw new IOException("Archive has no valid successful completion for case " + entry.name() + ".");
            }
        }
        if (index != lines.size()) {
            throw new IOException("Archive outcomes journal has unexpected entries after completion.");
        }
        return new JournalInspection(outcomes, partial);
    }

    private static double mean(List<String> lines, ExperimentManifest.Case entry) throws IOException {
        String field = entry instanceof ExperimentManifest.Graph
                ? "max_rank_propagation_ns" : "distributed_end_to_end_ns";
        int expectedTrials = entry.trials();
        if (lines.isEmpty()) {
            throw new IOException("Archive CSV is missing its header.");
        }
        var header = List.of(lines.getFirst().split(",", -1));
        if (new HashSet<>(header).size() != header.size()) {
            throw new IOException("Archive CSV has a duplicate column.");
        }
        int index = header.indexOf(field);
        int trialIndex = header.indexOf("trial");
        if (index < 0 || trialIndex < 0) {
            throw new IOException("Archive CSV schema does not match the benchmark.");
        }
        var trialIds = new HashSet<Integer>();
        var executions = new HashSet<UUID>();
        double sum = 0;
        for (String line : lines.subList(1, lines.size())) {
            var columns = line.split(",", -1);
            if (columns.length != header.size()) {
                throw new IOException("Archive has an invalid or unverified measurement.");
            }
            int trial = validateTrialId(columns[trialIndex], trialIds, expectedTrials);
            if (entry instanceof ExperimentManifest.Graph graph) {
                validateGraphRow(header, columns, graph);
                validateExecutionId(header, columns, executions);
            } else if (entry instanceof ExperimentManifest.Socket socket) {
                validateSocketRow(header, columns, socket);
                requireField(header, columns, "first_mode", trial % 2 == 1 ? "sequential" : "distributed");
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
        if (trialIds.size() != expectedTrials) {
            throw new IOException("Archive CSV is missing one or more required trials.");
        }
        return sum / expectedTrials;
    }

    private static int validateTrialId(String field, Set<Integer> seen, int expectedTrials) throws IOException {
        int trial;
        try {
            trial = Integer.parseInt(field);
        } catch (NumberFormatException failure) {
            throw new IOException("Archive CSV trial is not a valid number.", failure);
        }
        if (trial < 1 || trial > expectedTrials || !field.equals(Integer.toString(trial))) {
            throw new IOException("Archive CSV trial is outside the expected identities: " + field);
        }
        if (!seen.add(trial)) {
            throw new IOException("Archive CSV has a duplicate trial: " + trial);
        }
        return trial;
    }

    private static void validateExecutionId(List<String> header, String[] row, Set<UUID> seen) throws IOException {
        int position = header.indexOf("execution_id");
        if (position < 0) {
            throw new IOException("Archive CSV is missing execution_id.");
        }
        UUID id;
        try {
            id = UUID.fromString(row[position]);
            if (!id.toString().equals(row[position])) {
                throw new IllegalArgumentException("Expected canonical UUID.");
            }
        } catch (IllegalArgumentException failure) {
            throw new IOException("Archive CSV execution_id is invalid.", failure);
        }
        if (!seen.add(id)) {
            throw new IOException("Archive CSV has a duplicate execution_id: " + id);
        }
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
        if (position < 0) {
            throw new IOException("Archive CSV field " + field + " is missing.");
        }
        String actual = row[position];
        if (!actual.equals(expected.toString())) {
            throw new IOException("Archive CSV field " + field + " expected '" + preview(expected.toString())
                    + "' but found '" + preview(actual) + "'.");
        }
    }

    private static String preview(String value) {
        int limit = 80;
        String trimmed = value.substring(0, Math.min(value.length(), limit)).replaceAll("\\p{Cntrl}", "?");
        return value.length() > limit ? trimmed + "..." : trimmed;
    }

    static String csvName(ExperimentManifest.Case entry) {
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
        return ExperimentProvenance.revision(root);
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
            } else if (args.length == 2 && "inspect".equals(args[0])) {
                var journal = inspect(root, Path.of(args[1]));
                for (var outcome : journal.cases()) {
                    System.out.printf("%s\t%s\t%s%n", outcome.name(), outcome.status(), outcome.detail());
                }
                if (journal.discardedPartialRecord()) {
                    System.out.println("Ignored a partial final journal record.");
                }
            } else if (args.length == 3 && "compare".equals(args[0])) {
                for (var comparison : compare(root, Path.of(args[1]), Path.of(args[2]))) {
                    System.out.printf(Locale.ROOT, "%s %.0f ns to %.0f ns, ratio %.4f%n", comparison.caseName(),
                            comparison.originalMeanNanos(), comparison.newMeanNanos(), comparison.ratio());
                }
            } else {
                System.err.println("Usage: ExperimentArchive create-graph manifest name ranks computers steps scenario "
                        + "exchange warmups trials | {run|replay} manifest classes archive-dir | inspect run-dir | compare original newer");
                System.exit(2);
            }
        } catch (IOException | IllegalArgumentException failure) {
            System.err.println("Experiment archive failed: " + failure.getMessage());
            System.exit(1);
        }
    }
}
