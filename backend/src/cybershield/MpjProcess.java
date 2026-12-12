package cybershield;

import cybershield.MpjExecutionException.Reason;
import java.io.File;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/** Local MPJ process lifecycle shared by the batch and graph adapters. */
final class MpjProcess {
    record Run(Duration processElapsed, List<String> output, MpjOutputStats outputStats) {
    }

    private MpjProcess() {
    }

    static void validateLimits(int ranks, Duration timeout) {
        if (ranks < 1 || ranks > 12) {
            throw new IllegalArgumentException("Choose between 1 and 12 MPI ranks.");
        }
        if (timeout.isNegative() || timeout.isZero() || timeout.compareTo(Duration.ofHours(24)) > 0) {
            throw new IllegalArgumentException("Use a positive MPJ timeout of at most 24 hours.");
        }
    }

    static Run run(MpjBatchExecution.Environment environment, int ranks, Duration timeout,
            String program, List<String> programArguments, MpjOutputLimits limits, Consumer<String> onOutput)
            throws IOException, InterruptedException {
        Path core = environment.classes();
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        var arguments = new ArrayList<>(List.of(java.toString(), "-Dfile.encoding=UTF-8", "-jar",
                environment.mpjHome().resolve("lib/starter.jar").toString(), "-np", Integer.toString(ranks),
                "-dev", "multicore", "-cp", core.resolve("mpi") + File.pathSeparator + core,
                "cybershieldmpi." + program));
        arguments.addAll(programArguments);
        var builder = new ProcessBuilder(arguments).directory(core.toFile()).redirectErrorStream(true);
        builder.environment().put("MPJ_HOME", environment.mpjHome().toString());
        return execute(builder, timeout, program, limits, onOutput);
    }

    static Run execute(ProcessBuilder builder, Duration timeout, String program, MpjOutputLimits limits,
            Consumer<String> onOutput) throws IOException, InterruptedException {
        long started = System.nanoTime();
        Process process;
        try {
            process = builder.start();
        } catch (IOException failure) {
            throw new MpjExecutionException(Reason.START_FAILED, program, "Could not start MPJ " + program + ".", failure);
        }
        var tree = new MpjProcessTree(process);
        var observer = new MpjOutputObserver(onOutput);
        var output = new FutureTask<>(() -> MpjOutput.collect(process.getInputStream(), limits, observer));
        var reader = new Thread(output, "CyberShield-MPJ-output");
        reader.setDaemon(true);
        try {
            reader.start();
            if (!tree.awaitExit(remaining(timeout, started))) {
                throw new MpjExecutionException(Reason.PROCESS_TIMEOUT, program,
                        "MPJ " + program + " exceeded its process timeout.", null);
            }
            Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
            tree.stopRemainingChildren();
            var captured = output.get(remaining(timeout, started), TimeUnit.NANOSECONDS);
            observer.finish(remaining(timeout, started));
            Throwable observerFailure = observer.failure();
            var outputStats = observer.stats(captured.stats());
            if (process.exitValue() != 0) {
                var failure = new MpjExecutionException(Reason.EXIT_FAILURE, program, process.exitValue(),
                        "MPJ launcher exited with code " + process.exitValue() + ".", null, captured.lines(), outputStats);
                if (observerFailure != null) {
                    failure.addSuppressed(observerFailure);
                }
                throw failure;
            }
            if (observerFailure != null) {
                throw new MpjExecutionException(Reason.OBSERVER_FAILURE, program, process.exitValue(),
                        "MPJ output observer failed.", observerFailure, captured.lines(), outputStats);
            }
            return new Run(elapsed, captured.lines(), outputStats);
        } catch (TimeoutException failure) {
            throw new MpjExecutionException(Reason.OUTPUT_TIMEOUT, program, "Timed out reading MPJ output.", failure);
        } catch (ExecutionException failure) {
            throw new MpjExecutionException(Reason.OUTPUT_FAILURE, program, "Could not read MPJ output.", failure.getCause());
        } finally {
            observer.close();
            tree.close();
            output.cancel(true);
        }
    }

    static boolean rankFailed(List<String> output) {
        return output.stream().anyMatch(MpjProcess::rankFailureLine);
    }

    static boolean rankFailureLine(String line) {
        return line.contains("InvocationTargetException") || line.startsWith("Caused by:")
                || line.startsWith("Exception in thread") || MpjRankEvent.reportsFailure(line);
    }

    private static long remaining(Duration timeout, long started) {
        return Math.max(0, timeout.toNanos() - (System.nanoTime() - started));
    }

}
