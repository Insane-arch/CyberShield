package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class MpjBatchExecutionChecks {
    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static void expectInvalidResult(List<String> lines, String diagnostic) {
        try {
            MpjBatchResult.parse(lines);
            throw new AssertionError("Accepted invalid MPI result: " + lines);
        } catch (IllegalArgumentException expected) {
            check(expected.getMessage().contains(diagnostic), "Wrong result diagnostic: " + expected.getMessage());
        }
    }

    private static void verifyMissingStarter(Path classes) throws IOException {
        Path home = Files.createTempDirectory("cybershield-incomplete-mpj-");
        Path library = home.resolve("lib");
        Path jar = library.resolve("mpj.jar");
        try {
            Files.createDirectory(library);
            Files.createFile(jar);
            try {
                new MpjBatchExecution.Environment(home, classes);
                throw new AssertionError("Accepted an MPJ installation without starter.jar.");
            } catch (IllegalArgumentException expected) {
                check(expected.getMessage().contains("lib/starter.jar"), "Missing starter jar was not identified.");
            }
        } finally {
            Files.deleteIfExists(jar);
            Files.deleteIfExists(library);
            Files.delete(home);
        }
    }

    private static void verifyMissingEntryPoint(Path mpjHome) throws Exception {
        Path classes = Files.createTempDirectory("cybershield-missing-mpi-classes-");
        try {
            var empty = new MpjBatchExecution.Environment(mpjHome, classes);
            var config = new MpjBatchExecution.Configuration(empty, 1, 8, 7, 1, false, Duration.ofSeconds(5));
            try {
                MpjBatchExecution.run(config, line -> {
                    throw new AssertionError("Launcher output before entry-point validation.");
                });
                throw new AssertionError("Missing BatchSimulation class was accepted.");
            } catch (IOException expected) {
                check(expected.getMessage().contains("compile BatchSimulation"), "Missing MPI class was not identified.");
            }
        } finally {
            Files.delete(classes);
        }
    }

    public static void main(String[] args) throws Exception {
        verifyMissingStarter(Path.of(args[0]));
        var environment = MpjBatchExecution.Environment.discover(Path.of(args[0]));
        verifyMissingEntryPoint(environment.mpjHome());
        var configuration = new MpjBatchExecution.Configuration(environment, 5, 8, 7, 2, true, Duration.ofSeconds(30));
        List<String> streamed = new ArrayList<>();
        var run = MpjBatchExecution.run(configuration, streamed::add);
        check(run.result().ranks() == 5 && run.result().roundRobin() && run.result().compromisedTotal() == 9,
                "MPJ result did not match the requested run");
        check(run.output().equals(streamed) && !run.processElapsed().isZero(), "MPJ diagnostics or timing were lost");
        var expected = DistributedBatch.chainWorkload(8, 7, 2).stream()
                .map(DistributedBatch.Task::sequentialTotal).toList();
        check(run.result().tasks().stream().map(MpjBatchResult.Task::workerTotal).toList().equals(expected),
                "Structured MPI totals disagree with the common sequential workload");
        check(MpjBatchResult.parse(run.result().toLines()).equals(run.result()), "Structured result round trip failed");
        var duplicate = new ArrayList<>(run.result().toLines());
        duplicate.set(2, duplicate.get(1));
        expectInvalidResult(duplicate, "Invalid MPI result for task 2");
        var malformed = new ArrayList<>(run.result().toLines());
        String[] fields = malformed.get(1).split(",", -1);
        fields[3] = "invalid-rank";
        malformed.set(1, String.join(",", fields));
        expectInvalidResult(malformed, "invalid-rank");
        var wrongAggregate = new ArrayList<>(run.result().toLines());
        String[] header = wrongAggregate.get(0).split(",", -1);
        header[6] = Integer.toString(run.result().compromisedTotal() + 1);
        wrongAggregate.set(0, String.join(",", header));
        expectInvalidResult(wrongAggregate, "MPI batch total disagrees");
        try {
            MpjBatchResult.parse(run.result().toLines().subList(0, 2));
            throw new AssertionError("Accepted incomplete structured output");
        } catch (IllegalArgumentException expectedFailure) {
            check(expectedFailure.getMessage().contains("complete batch"), "Wrong incomplete-result diagnostic");
        }
        try {
            var tooShort = new MpjBatchExecution.Configuration(environment, 5, 8, 7, 2, true, Duration.ofNanos(1));
            MpjBatchExecution.run(tooShort, line -> {});
            throw new AssertionError("MPJ process did not honor its deadline");
        } catch (IOException expectedFailure) {
            check(expectedFailure.getMessage().contains("timeout"), "Wrong process timeout diagnostic");
        }
        var essentialsOnly = new MpjBatchExecution.Configuration(environment, 3, 8, 7, 2, false,
                Duration.ofSeconds(30), new MpjOutputLimits(0, 0, 256));
        var compact = MpjBatchExecution.run(essentialsOnly, line -> {});
        check(compact.result().compromisedTotal() == 9 && compact.outputStats().droppedLines() > 0
                && compact.output().stream().allMatch(MpjBatchResult::requiredOutput),
                "Low retention evicted a required batch result");
        System.out.println("PASS: Configurable MPJ execution, structured results, progress and process deadline");
    }
}
