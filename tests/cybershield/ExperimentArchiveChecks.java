package cybershield;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;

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
        var graph = new ExperimentManifest.Graph("graph", 11, 5, 0, 3, MpjGraphResult.Exchange.BLOCKING, 0, 1);
        var socket = new ExperimentManifest.Socket("socket", 11, 5, 3, DistributedBatch.Scheduling.DYNAMIC,
                List.of(workerPort), 3, WorkerProtocol.FRAMED_V1, 0, 1);
        var manifest = ExperimentManifest.capture("unknown", List.of(graph, socket));
        Path input = archive.resolve("input.tsv");
        manifest.write(input);
        check(ExperimentManifest.read(input).equals(manifest), "Experiment manifest did not round trip");
        reject(manifest.serialize().replace("CYBERSHIELD_EXPERIMENT_V1", "CYBERSHIELD_EXPERIMENT_V2"));
        reject(manifest.serialize().replace("socket\tsocket", "socket\tGRAPH"));
        reject(manifest.serialize().replace("graph\tgraph", "graph\t../graph"));
        reject(manifest.serialize().replace("\t" + workerPort + "\t", "\t0\t"));
        try {
            ExperimentArchive.run(project, Path.of("..", "out"), project.relativize(archive), manifest);
            throw new AssertionError("Accepted a path outside of the project");
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains("project-relative"), "Wrong path validation error");
        }

        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Process process = new ProcessBuilder(java, "-cp", classes.toString(), "cybershield.WorkerServer",
                "127.0.0.1", Integer.toString(workerPort), "5000", "2", Integer.toString(healthPort))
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
            var commands = Files.readAllLines(replay.directory().resolve("commands.tsv"));
            check(commands.getFirst().startsWith("graph\tjava\t-cp\tout\t")
                    && commands.getLast().contains("\t127.0.0.1\t"), "Commands are not project-relative");
            check(process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0, "Worker did not finish both runs");

            var failure = ExperimentArchive.run(project, relativeClasses, relativeArchive,
                    ExperimentManifest.capture("unknown", List.of(socket)));
            check(failure.failed() == 1 && !Files.exists(failure.directory().resolve("case-socket.csv"))
                    && Files.readString(failure.directory().resolve("outcomes.tsv")).contains("socket\tFAILED\t"),
                    "Failed case lost its journal or produced measurement data");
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
        System.out.println("PASS: Versioned mixed experiments, ordered replay, preserved CSVs and failure journal");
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
