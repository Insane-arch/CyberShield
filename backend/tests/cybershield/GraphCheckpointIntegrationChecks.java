package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;

public final class GraphCheckpointIntegrationChecks {
    public static void main(String[] args) throws Exception {
        var environment = MpjBatchExecution.Environment.discover(Path.of(args[0]));
        var original = new MpjGraphExecution.Configuration(environment, 3, 11, 8, 0,
                MpjGraphResult.Exchange.BLOCKING, false, true, Duration.ofSeconds(30));
        var repartitioned = new MpjGraphExecution.Configuration(environment, 5, 11, 8, 0,
                MpjGraphResult.Exchange.NONBLOCKING, false, true, Duration.ofSeconds(30));
        Path directory = Files.createTempDirectory("cybershield-mpi-restart-check-");
        Path file = directory.resolve(GraphCheckpoint.FILE_NAME);
        try {
            var stop = MpjGraphExecution.saveAndStop(original,
                    new MpjGraphExecution.Checkpoints(directory, 4, null), line -> {});
            check(stop.snapshot().completedSteps() == 4, "Stopped at the wrong step");
            byte[] valid = Files.readAllBytes(file);
            var resume = new MpjGraphExecution.Checkpoints(null, 0, directory);
            var uninterrupted = MpjGraphExecution.run(original, line -> {});
            var resumed = MpjGraphExecution.run(repartitioned, resume, line -> {});
            check(resumed.result().compromised() == 9 && resumed.result().compromised() == uninterrupted.result().compromised(),
                    "Repartitioned restart changed the verified result");
            check(resumed.result().startingStep() == 4 && resumed.result().executedSteps() == 4
                    && resumed.verifiedSnapshots() == 5, "Restart did not verify the saved boundary and all remaining steps");
            check(resumed.result().ranks().stream().mapToLong(MpjGraphResult.Rank::sentPayloads).sum() == 32,
                    "Restart counted pre-checkpoint payloads within the new process");
            check(MpjGraphResult.parse(resumed.output()).equals(resumed.result()), "Resumed graph protocol did not round trip");

            var wrongScenario = new MpjGraphExecution.Configuration(environment, 3, 11, 8, 1,
                    MpjGraphResult.Exchange.BLOCKING, false, Duration.ofSeconds(30));
            verifyRefusal(wrongScenario, resume, "workload does not match");
            check(Arrays.equals(valid, Files.readAllBytes(file)), "An incompatible graph modified the checkpoint");
            byte[] corrupt = valid.clone();
            corrupt[corrupt.length - 1] ^= 1;
            Files.write(file, corrupt);
            verifyRefusal(repartitioned, resume, "checksum mismatch");
            check(Arrays.equals(corrupt, Files.readAllBytes(file)), "A failed restart modified its input");
            Files.delete(file);
            verifyConvergedRestart(environment, directory);
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(directory.resolve(GraphCheckpoint.FILE_NAME + ".lock"));
            Files.delete(directory);
        }
        System.out.println("PASS: Separate MPJ restart, repartition, equivalence, corruption and incompatible workload.");
    }

    private static void verifyConvergedRestart(MpjBatchExecution.Environment environment, Path directory)
            throws Exception {
        var configuration = new MpjGraphExecution.Configuration(environment, 5, 3, 10, 0,
                MpjGraphResult.Exchange.NONBLOCKING, true, true, Duration.ofSeconds(30));
        var stopped = MpjGraphExecution.saveAndStop(configuration,
                new MpjGraphExecution.Checkpoints(directory, 10, null), line -> {});
        check(stopped.snapshot().completedSteps() == 3 && stopped.snapshot().converged(),
                "The convergence boundary was not saved before stopping");
        var resumed = MpjGraphExecution.run(configuration,
                new MpjGraphExecution.Checkpoints(directory, 2, directory), line -> {});
        check(resumed.result().startingStep() == 3 && resumed.result().executedSteps() == 0
                && resumed.result().compromised() == 3 && resumed.verifiedSnapshots() == 1,
                "A converged checkpoint should verify and finish without repeating steps");
    }

    private static void verifyRefusal(MpjGraphExecution.Configuration configuration,
            MpjGraphExecution.Checkpoints checkpoints, String message) throws Exception {
        var output = new StringBuffer();
        try {
            MpjGraphExecution.run(configuration, checkpoints, line -> output.append(line).append('\n'));
            throw new AssertionError("Accepted an invalid graph checkpoint");
        } catch (IOException expected) {
            check(output.toString().contains(message) && !output.toString().contains(MpjGraphResult.VERIFIED),
                    "Wrong restart failure: " + output);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
