package cybershield;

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
import java.util.concurrent.atomic.AtomicReference;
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
        Process process = builder.start();
        var observerFailure = new AtomicReference<Throwable>();
        var output = new FutureTask<>(() -> MpjOutput.collect(process.getInputStream(), limits,
                line -> notifyObserver(onOutput, observerFailure, line)));
        var reader = new Thread(output, "CyberShield-MPJ-output");
        reader.setDaemon(true);
        try {
            reader.start();
            if (!process.waitFor(remaining(timeout, started), TimeUnit.NANOSECONDS)) {
                throw new IOException("MPJ " + program + " exceeded its process timeout.");
            }
            Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
            var captured = output.get(remaining(timeout, started), TimeUnit.NANOSECONDS);
            if (process.exitValue() != 0) {
                var failure = new IOException("MPJ launcher exited with code " + process.exitValue() + ".");
                if (observerFailure.get() != null) {
                    failure.addSuppressed(observerFailure.get());
                }
                throw failure;
            }
            if (observerFailure.get() != null) {
                throw new IOException("MPJ output observer failed.", observerFailure.get());
            }
            return new Run(elapsed, captured.lines(), captured.stats());
        } catch (TimeoutException failure) {
            throw new IOException("Timed out reading MPJ output.", failure);
        } catch (ExecutionException failure) {
            throw new IOException("Could not read MPJ output.", failure.getCause());
        } finally {
            if (process.isAlive()) {
                process.descendants().forEach(ProcessHandle::destroyForcibly);
                process.destroyForcibly();
            }
            output.cancel(true);
        }
    }

    private static void notifyObserver(Consumer<String> observer, AtomicReference<Throwable> failure, String line) {
        if (failure.get() == null) {
            try {
                observer.accept(line);
            } catch (RuntimeException | Error rejected) {
                failure.set(rejected);
            }
        }
    }

    static boolean rankFailed(List<String> output) {
        return output.stream().anyMatch(MpjProcess::rankFailureLine);
    }

    static boolean rankFailureLine(String line) {
        return line.contains("InvocationTargetException") || line.startsWith("Caused by:")
                || line.startsWith("Exception in thread");
    }

    private static long remaining(Duration timeout, long started) {
        return Math.max(0, timeout.toNanos() - (System.nanoTime() - started));
    }

}
