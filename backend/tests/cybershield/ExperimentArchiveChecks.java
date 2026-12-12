package cybershield;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class ExperimentArchiveChecks {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    public static void main(String[] args) throws Exception {
        Path classes = Path.of(args[0]).toRealPath();
        Path project = classes.getParent();
        Path archive = Files.createTempDirectory(project, "experiment-checks-");
        var loopback = InetAddress.getByName("127.0.0.1");
        int workerPort;
        int healthPort;
        try (var worker = new ServerSocket(0, 1, loopback); var health = new ServerSocket(0, 1, loopback)) {
            workerPort = worker.getLocalPort();
            healthPort = health.getLocalPort();
        }
        var graph = new ExperimentManifest.Graph("graph", 11, 5, 0, 3, MpjGraphResult.Exchange.BLOCKING, 0, 2);
        var socket = new ExperimentManifest.Socket("socket", 11, 5, 3, DistributedBatch.Scheduling.DYNAMIC,
                List.of(workerPort), 3, WorkerProtocol.FRAMED_V1, 0, 1);
        var manifest = ExperimentManifest.capture("unknown", List.of(graph, socket));
        check(ExperimentArchive.incompatibleField(graph,
                new ExperimentManifest.Graph("graph", 11, 5, 0, 5, MpjGraphResult.Exchange.NONBLOCKING, 0, 2)) == null,
                "Equivalent graph workloads should compare across rank counts and exchange modes");
        check("scenario".equals(ExperimentArchive.incompatibleField(graph,
                new ExperimentManifest.Graph("graph", 11, 5, 2, 5, MpjGraphResult.Exchange.NONBLOCKING, 0, 2))),
                "Graph comparison must reject different defence scenarios");
        check(ExperimentArchive.incompatibleField(socket,
                new ExperimentManifest.Socket("socket", 11, 5, 3, DistributedBatch.Scheduling.ROUND_ROBIN,
                        List.of(12345, 12346), 1, WorkerProtocol.LEGACY, 0, 1)) == null,
                "Equivalent socket workloads should compare across execution strategies");
        check("backend".equals(ExperimentArchive.incompatibleField(socket,
                new ExperimentManifest.Graph("socket", 11, 5, 0, 3, MpjGraphResult.Exchange.BLOCKING, 0, 1))),
                "Graph and socket timing intervals differ");
        Path input = archive.resolve("input.tsv");
        manifest.write(input);
        check(ExperimentManifest.read(input).equals(manifest), "Experiment manifest did not round trip");
        reject(manifest.serialize().replace("CYBERSHIELD_EXPERIMENT_V1", "CYBERSHIELD_EXPERIMENT_V2"));
        reject(manifest.serialize().replace("socket\tsocket", "socket\tGRAPH"));
        reject(manifest.serialize().replace("graph\tgraph", "graph\t../graph"));
        reject(manifest.serialize().replace("\t" + workerPort + "\t", "\t0\t"));
        reject(manifest.serialize().replace(manifest.id().toString(), "0-0-0-0-1"));
        reject(manifest.serialize().replace("graph\tgraph\t11", "graph\tgraph\t+11"));
        reject(manifest.serialize().replace("graph\tgraph\t11", "graph\tgraph\t011"));
        var missingField = new ArrayList<>(manifest.serialize().lines().toList());
        for (int index = 0; index < missingField.size(); index++) {
            String line = missingField.get(index);
            if (line.startsWith("graph\tgraph\t")) {
                missingField.set(index, line.substring(0, line.lastIndexOf('\t')));
                break;
            }
        }
        reject(String.join("\n", missingField) + "\n");
        verifyJournalRecovery(project, classes, archive, graph, socket);
        try {
            ExperimentArchive.run(project, Path.of("..", "out"), project.relativize(archive), manifest);
            throw new AssertionError("Accepted a path outside of the project");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("project-relative"), "Wrong path validation error");
        }

        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(java, "-cp", classes.toString(), "cybershield.WorkerServer",
                "127.0.0.1", Integer.toString(workerPort), "5000", "4", Integer.toString(healthPort))
                .redirectErrorStream(true).start();
        try {
            var health = new InetSocketAddress(loopback, healthPort);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (WorkerHealth.check(health, 200).state() != WorkerHealth.State.READY) {
                check(System.nanoTime() < deadline, "Loopback worker did not start");
                Thread.sleep(20);
            }
            Path relativeClasses = project.relativize(classes);
            Path relativeArchive = project.relativize(archive);
            var original = ExperimentArchive.run(project, relativeClasses, relativeArchive, manifest);
            check(original.completed() == 2 && original.failed() == 0, "Initial mixed experiment failed");
            String provenance = Files.readString(original.directory().resolve(ExperimentEvidence.EXECUTION));
            check(provenance.contains("checkoutState\tunknown") && provenance.contains("mpjDevice\tmulticore")
                    && provenance.matches("(?s).*compiledClassCount\\t[1-9][0-9]*\\R.*compiledClassesSha256\\t[a-f0-9]{64}\\R.*")
                    && provenance.matches("(?s).*mpjStarterSha256\\t[a-f0-9]{64}\\R.*mpjLibrarySha256\\t[a-f0-9]{64}\\R.*"),
                    "Execution provenance omitted checkout, class, or runtime identities");
            try {
                ExperimentArchive.run(project, relativeClasses, relativeArchive, manifest);
                throw new AssertionError("Reused an existing archive");
            } catch (FileAlreadyExistsException expected) {
                check(Files.isRegularFile(original.directory().resolve("case-graph.csv")), "First archive disappeared");
            }
            var replayed = manifest.replay("unknown");
            var replay = ExperimentArchive.run(project, relativeClasses, relativeArchive, replayed);
            check(replayed.replayOf().equals(manifest.id()) && replay.completed() == 2 && replay.failed() == 0,
                    "Replay did not retain lineage or reproduce both cases");
            var comparisons = ExperimentArchive.compare(project, project.relativize(original.directory()),
                    project.relativize(replay.directory()));
            check(comparisons.stream().map(ExperimentArchive.Comparison::caseName).toList()
                    .equals(List.of("graph", "socket")) && comparisons.stream().allMatch(c -> c.ratio() > 0),
                    "Comparison lost case order or timing");
            assertRejectedCsv(project, original, replay, "graph", "duplicate trial",
                    rows -> setCell(rows, 2, "trial", "1"));
            assertRejectedCsv(project, original, replay, "graph", "expected identities",
                    rows -> setCell(rows, 2, "trial", "3"));
            assertRejectedCsv(project, original, replay, "graph", "missing one or more required trials",
                    List::removeLast);
            assertRejectedCsv(project, original, replay, "graph", "duplicate execution_id",
                    rows -> setCell(rows, 2, "execution_id", cell(rows, 1, "execution_id")));
            assertRejectedCsv(project, original, replay, "graph", "newer case-graph.csv: Archive CSV field computers expected '11' but found '999'",
                    rows -> setCell(rows, 1, "computers", "999"));
            assertRejectedCsv(project, original, replay, "graph", "field partition_sizes",
                    rows -> setCell(rows, 1, "partition_sizes", "3|4|4"));
            assertRejectedCsv(project, original, replay, "graph", "field compromised",
                    rows -> setCell(rows, 1, "compromised", "7"));
            assertRejectedCsv(project, original, replay, "socket", "field workload_computers_steps_scenario",
                    rows -> setCell(rows, 1, "workload_computers_steps_scenario", "11/5/1|11/5/0|11/5/2"));
            assertRejectedCsv(project, original, replay, "socket", "field scheduling",
                    rows -> setCell(rows, 1, "scheduling", "CONTIGUOUS"));
            assertRejectedCsv(project, original, replay, "socket", "field worker_protocol",
                    rows -> setCell(rows, 1, "worker_protocol", "LEGACY"));
            assertRejectedCsv(project, original, replay, "socket", "field worker_ports",
                    rows -> setCell(rows, 1, "worker_ports", "65536"));
            assertRejectedArtifact(project, original, replay, "manifest.tsv", "position 2 (socket): field steps differs",
                    rows -> rows.set(3, rows.get(3).replace("socket\tsocket\t11\t5", "socket\tsocket\t11\t6")));
            assertRejectedArtifact(project, original, replay, "outcomes.tsv", "successful completion for case socket",
                    rows -> rows.set(rows.size() - 1, "socket\tFAILED\tIOException"));
            assertRejectedArtifact(project, original, replay, "outcomes.tsv", "successful completion for case socket",
                    List::removeLast);
            assertRejectedArtifact(project, original, replay, "outcomes.tsv", "unexpected entries",
                    rows -> rows.add(rows.getLast()));
            assertRejectedCsv(project, original, replay, "graph", "fingerprint mismatch for case-graph.csv",
                    rows -> setCell(rows, 1, "max_rank_propagation_ns", "0"));
            assertRejectedArtifact(project, original, replay, "commands.tsv", "fingerprint mismatch for commands.tsv",
                    rows -> rows.add("changed"));
            assertRejectedArtifact(project, original, replay, "integrity.tsv", "experiment identity",
                    rows -> rows.set(0, rows.getFirst().replace(replayed.id().toString(), manifest.id().toString())));
            var commands = Files.readAllLines(replay.directory().resolve("commands.tsv"));
            check(commands.getFirst().startsWith("graph\tjava\t-cp\tout\t")
                    && commands.getLast().contains("\t127.0.0.1\t"), "Commands are not project-relative");
            var alternateGraph = new ExperimentManifest.Graph("graph", 11, 5, 0, 5,
                    MpjGraphResult.Exchange.NONBLOCKING, 0, 2);
            var alternateSocket = new ExperimentManifest.Socket("socket", 11, 5, 3,
                    DistributedBatch.Scheduling.ROUND_ROBIN, List.of(workerPort), 3, WorkerProtocol.LEGACY, 0, 1);
            var variant = ExperimentArchive.run(project, relativeClasses, relativeArchive,
                    ExperimentManifest.capture("unknown", List.of(alternateGraph, alternateSocket)));
            check(variant.completed() == 2 && variant.failed() == 0, "Equivalent configuration experiment failed");
            check(ExperimentArchive.compare(project, project.relativize(original.directory()),
                    project.relativize(variant.directory())).size() == 2, "Equivalent executed configurations did not compare");
            verifyHistoricalArchive(project, archive, original, replay);
            verifyRecordedCommands(project, classes, archive, replay.directory(), workerPort);
            check(process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0, "Worker did not finish all runs");

            var failure = ExperimentArchive.run(project, relativeClasses, relativeArchive,
                    ExperimentManifest.capture("unknown", List.of(socket, graph)));
            var outcomes = ExperimentArchive.inspect(project, project.relativize(failure.directory()));
            check(failure.failed() == 1 && failure.completed() == 1
                    && Files.notExists(failure.directory().resolve("case-socket.csv"))
                    && Files.isRegularFile(failure.directory().resolve("case-graph.csv"))
                    && Files.notExists(failure.directory().resolve("integrity.tsv"))
                    && outcomes.cases().stream().map(ExperimentArchive.CaseOutcome::status).toList()
                            .equals(List.of(ExperimentArchive.CaseStatus.FAILED, ExperimentArchive.CaseStatus.COMPLETED)),
                    "Failed TCP case lost its journal or prevented the later verified MPI case");
            try {
                ExperimentArchive.compare(project, project.relativize(original.directory()),
                        project.relativize(failure.directory()));
                throw new AssertionError("Compared different configurations");
            } catch (IOException expected) {
                check(expected.getMessage().contains("different ordered cases"), "Wrong comparison diagnostic");
            }
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly();
                process.waitFor(5, TimeUnit.SECONDS);
            }
        }
        System.out.println("PASS: Versioned experiments, recorded CLI arguments, interruption and failure followed by success");
    }

    private static void verifyRecordedCommands(Path project, Path classes, Path archive, Path run, int workerPort)
            throws Exception {
        Path executableRoot = Files.createDirectory(archive.resolve("recorded project with spaces"));
        Path compiled = executableRoot.resolve(project.relativize(classes));
        try (var paths = Files.walk(classes)) {
            for (Path file : paths.filter(path -> path.toString().endsWith(".class") && Files.isRegularFile(path)).toList()) {
                Path target = compiled.resolve(classes.relativize(file));
                Files.createDirectories(target.getParent());
                Files.copy(file, target);
            }
        }
        Path output = Files.createDirectories(executableRoot.resolve(project.relativize(run)));
        for (String row : Files.readAllLines(run.resolve(ExperimentArchive.COMMANDS))) {
            String[] fields = row.split("\t", -1);
            Path log = executableRoot.resolve(fields[0] + ".log");
            Process command = new ProcessBuilder(Arrays.copyOfRange(fields, 1, fields.length))
                    .directory(executableRoot.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
            try {
                check(command.waitFor(45, TimeUnit.SECONDS) && command.exitValue() == 0,
                        "Recorded " + fields[0] + " arguments failed: " + Files.readString(log));
            } finally {
                if (command.isAlive()) {
                    command.descendants().forEach(ProcessHandle::destroyForcibly);
                    command.destroyForcibly();
                    command.waitFor(5, TimeUnit.SECONDS);
                }
            }
        }
        var graph = Files.readAllLines(output.resolve("case-graph.csv"));
        var socket = Files.readAllLines(output.resolve("case-socket.csv"));
        check(graph.size() == 3 && cell(graph, 2, "verified").equals("true")
                && cell(graph, 1, "exchange").equals("BLOCKING") && socket.size() == 2
                && cell(socket, 1, "scheduling").equals("DYNAMIC") && cell(socket, 1, "worker_protocol").equals("FRAMED_V1")
                && cell(socket, 1, "worker_ports").equals(Integer.toString(workerPort)),
                "Recorded command results did not preserve the verified graph and socket settings");
    }

    private static void verifyJournalRecovery(Path project, Path classes, Path archive, ExperimentManifest.Graph graph,
            ExperimentManifest.Socket socket) throws Exception {
        var manifest = ExperimentManifest.capture("unknown", List.of(graph, socket));
        Path torn = Files.createDirectory(archive.resolve("torn-journal"));
        manifest.write(torn.resolve(ExperimentArchive.ARCHIVED_MANIFEST));
        Path journal = torn.resolve(ExperimentArchive.JOURNAL);
        String partial = "case\tstatus\tdetail\ngraph\tSTARTED\t\ngraph\tCOMPLETED\tcase-gra";
        Files.writeString(journal, partial);
        var recovered = ExperimentArchive.inspect(project, project.relativize(torn));
        check(recovered.discardedPartialRecord()
                && recovered.cases().getFirst().status() == ExperimentArchive.CaseStatus.INTERRUPTED
                && recovered.cases().getLast().status() == ExperimentArchive.CaseStatus.PENDING
                && Files.readString(journal).equals(partial), "Torn journal recovery changed or overstated the evidence");

        var slow = new ExperimentManifest.Graph("interrupt-graph", 1000, 200, 0, 4,
                MpjGraphResult.Exchange.NONBLOCKING, 0, 1);
        var interrupt = ExperimentManifest.capture("unknown", List.of(slow, socket));
        Path interruptedDirectory = archive.resolve(interrupt.id().toString());
        Path interruptedJournal = interruptedDirectory.resolve(ExperimentArchive.JOURNAL);
        var outcome = new java.util.concurrent.atomic.AtomicReference<Exception>();
        var runner = new Thread(() -> {
            try {
                ExperimentArchive.run(project, project.relativize(classes), project.relativize(archive), interrupt);
            } catch (Exception failure) {
                outcome.set(failure);
            }
        });
        runner.start();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(8);
            while (!Files.isRegularFile(interruptedJournal) || !Files.readString(interruptedJournal).contains("\tSTARTED\t")) {
                check(runner.isAlive() && System.nanoTime() < deadline, "Graph archive did not start");
                Thread.sleep(5);
            }
        } finally {
            runner.interrupt();
            runner.join(10_000);
        }
        var recorded = ExperimentArchive.inspect(project, project.relativize(interruptedDirectory));
        check(!runner.isAlive() && !recorded.discardedPartialRecord()
                && recorded.cases().getFirst().status() == ExperimentArchive.CaseStatus.INTERRUPTED
                && recorded.cases().getLast().status() == ExperimentArchive.CaseStatus.PENDING
                && Files.notExists(interruptedDirectory.resolve("integrity.tsv")),
                "Live interruption lost its journal: outcome=" + outcome.get() + ", states=" + recorded.cases());
    }

    private static void verifyHistoricalArchive(Path project, Path archive, ExperimentArchive.Run original,
            ExperimentArchive.Run replay) throws IOException {
        Path copy = Files.createDirectory(archive.resolve("historical-fixture"));
        try (var artifacts = Files.list(replay.directory())) {
            for (Path artifact : artifacts.toList()) {
                if (!artifact.getFileName().toString().equals("integrity.tsv")) {
                    Files.copy(artifact, copy.resolve(artifact.getFileName()));
                }
            }
        }
        Path left = project.relativize(original.directory());
        Path right = project.relativize(copy);
        try {
            ExperimentArchive.compare(project, left, right);
            throw new AssertionError("Current archive without an integrity record compared successfully");
        } catch (IOException expected) {
            check(expected.getMessage().contains("integrity.tsv"), "Wrong missing-integrity diagnostic");
        }

        Path execution = copy.resolve("execution.tsv");
        Files.writeString(execution, Files.readString(execution).replace("CYBERSHIELD_EXECUTION_V2",
                "CYBERSHIELD_EXECUTION_V1"));
        Path socket = copy.resolve("case-socket.csv");
        var oldRows = Files.readAllLines(socket).stream().map(line -> {
            String[] fields = line.split(",", -1);
            return String.join(",", Arrays.copyOf(fields, fields.length - 2));
        }).toList();
        Files.write(socket, oldRows);
        check(ExperimentArchive.compare(project, left, right).size() == 2,
                "Historical graph and TCP result schemas did not compare");
    }

    private static void assertRejectedCsv(Path project, ExperimentArchive.Run original, ExperimentArchive.Run replay,
            String caseName, String diagnostic, Consumer<List<String>> edit) throws IOException {
        assertRejectedArtifact(project, original, replay, "case-" + caseName + ".csv", diagnostic, edit);
    }

    private static void assertRejectedArtifact(Path project, ExperimentArchive.Run original, ExperimentArchive.Run replay,
            String name, String diagnostic, Consumer<List<String>> edit) throws IOException {
        Path artifact = replay.directory().resolve(name);
        byte[] saved = Files.readAllBytes(artifact);
        try {
            List<String> altered = new ArrayList<>(Files.readAllLines(artifact));
            edit.accept(altered);
            Files.write(artifact, altered);
            try {
                ExperimentArchive.compare(project, project.relativize(original.directory()),
                        project.relativize(replay.directory()));
                throw new AssertionError("Accepted modified experiment artifact " + name);
            } catch (IOException failure) {
                check(failure.getMessage().contains(diagnostic), "Wrong comparison diagnostic: " + failure);
            }
        } finally {
            Files.write(artifact, saved);
        }
    }

    private static int column(List<String> rows, String name) {
        return Arrays.asList(rows.getFirst().split(",", -1)).indexOf(name);
    }

    private static String cell(List<String> rows, int row, String name) {
        return rows.get(row).split(",", -1)[column(rows, name)];
    }

    private static void setCell(List<String> rows, int row, String name, String value) {
        String[] fields = rows.get(row).split(",", -1);
        fields[column(rows, name)] = value;
        rows.set(row, String.join(",", fields));
    }

    private static void reject(String manifest) {
        try {
            ExperimentManifest.parse(manifest);
            throw new AssertionError("Accepted invalid experiment manifest");
        } catch (IllegalArgumentException expected) {
            // No backend runs until the entire manifest validates.
        }
    }
}
