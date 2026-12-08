package cybershield;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

/** Launches a verified MPJ batch in a separate local JVM. */
public final class MpjBatchExecution {
    public record Environment(Path mpjHome, Path classes) {
        public Environment {
            mpjHome = mpjHome.toAbsolutePath().normalize();
            classes = classes.toAbsolutePath().normalize();
            if (!Files.isRegularFile(mpjHome.resolve("lib/starter.jar"))
                    || !Files.isRegularFile(mpjHome.resolve("lib/mpj.jar"))) {
                throw new IllegalArgumentException("MPJ_HOME must contain lib/starter.jar and lib/mpj.jar.");
            }
            if (!Files.isRegularFile(classes.resolve("mpi/cybershieldmpi/BatchSimulation.class"))
                    || !Files.isRegularFile(classes.resolve("cybershield/MpjBatchResult.class"))) {
                throw new IllegalArgumentException("Select the compiled class directory from scripts/build-mpj.ps1.");
            }
        }

        public static Environment discover(Path classes) {
            String configured = System.getenv("MPJ_HOME");
            if (configured == null || configured.isBlank()) {
                throw new IllegalArgumentException("Set MPJ_HOME to the MPJ Express installation.");
            }
            return new Environment(Path.of(configured), classes);
        }
    }

    public record Configuration(Environment environment, int ranks, int computers, int steps, int tasks,
            boolean roundRobin, Duration timeout) {
        public Configuration {
            Objects.requireNonNull(environment, "environment");
            Objects.requireNonNull(timeout, "timeout");
            if (ranks < 1 || ranks > 12) {
                throw new IllegalArgumentException("Choose between 1 and 12 MPI ranks.");
            }
            if (timeout.isNegative() || timeout.isZero() || timeout.compareTo(Duration.ofHours(24)) > 0) {
                throw new IllegalArgumentException("Use a positive MPJ timeout of at most 24 hours.");
            }
            DistributedBatch.chainWorkload(computers, steps, tasks);
        }
    }

    public record Run(MpjBatchResult result, Duration processElapsed, List<String> output) {
        public Run {
            output = List.copyOf(output);
        }
    }

    private MpjBatchExecution() {
    }

    /** Runs synchronously and invokes the progress consumer on an output-reader thread. */
    public static Run run(Configuration configuration, Consumer<String> onOutput)
            throws IOException, InterruptedException {
        Objects.requireNonNull(onOutput, "onOutput");
        Environment environment = configuration.environment();
        Path core = environment.classes();
        Path java = Path.of(System.getProperty("java.home"), "bin", "java");
        var arguments = new ArrayList<>(List.of(java.toString(), "-Dfile.encoding=UTF-8", "-jar",
                environment.mpjHome().resolve("lib/starter.jar").toString(), "-np", Integer.toString(configuration.ranks()),
                "-dev", "multicore", "-cp", core.resolve("mpi") + File.pathSeparator + core,
                "cybershieldmpi.BatchSimulation", Integer.toString(configuration.computers()),
                Integer.toString(configuration.steps()), Integer.toString(configuration.tasks()), "--structured"));
        if (configuration.roundRobin()) {
            arguments.add("--round-robin");
        }
        var builder = new ProcessBuilder(arguments).directory(core.toFile()).redirectErrorStream(true);
        builder.environment().put("MPJ_HOME", environment.mpjHome().toString());
        long started = System.nanoTime();
        Process process = builder.start();
        var output = new FutureTask<>(() -> readOutput(process, onOutput));
        var reader = new Thread(output, "CyberShield-MPJ-output");
        reader.setDaemon(true);
        try {
            reader.start();
            if (!process.waitFor(remaining(configuration, started), TimeUnit.NANOSECONDS)) {
                throw new IOException("MPJ batch exceeded its process timeout.");
            }
            Duration elapsed = Duration.ofNanos(System.nanoTime() - started);
            List<String> lines = output.get(remaining(configuration, started), TimeUnit.NANOSECONDS);
            if (process.exitValue() != 0) {
                throw new IOException("MPJ launcher exited with code " + process.exitValue() + ".");
            }
            MpjBatchResult result = parse(configuration, lines);
            return new Run(result, elapsed, lines);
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

    private static long remaining(Configuration configuration, long started) {
        return Math.max(0, configuration.timeout().toNanos() - (System.nanoTime() - started));
    }

    private static List<String> readOutput(Process process, Consumer<String> onOutput) throws IOException {
        List<String> lines = new ArrayList<>();
        try (var reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
                onOutput.accept(line);
            }
        }
        return lines;
    }

    private static MpjBatchResult parse(Configuration configuration, List<String> output) throws IOException {
        try {
            if (output.stream().anyMatch(line -> line.contains("InvocationTargetException")
                    || line.startsWith("Caused by:") || line.startsWith("Exception in thread"))) {
                throw new IllegalArgumentException("An MPJ rank reported an execution error.");
            }
            MpjBatchResult result = MpjBatchResult.parse(output);
            String marker = "All " + configuration.tasks() + " batch results match local and expected totals.";
            if (!output.contains(marker) || result.ranks() != configuration.ranks()
                    || result.computers() != configuration.computers() || result.steps() != configuration.steps()
                    || result.tasks().size() != configuration.tasks() || result.roundRobin() != configuration.roundRobin()) {
                throw new IllegalArgumentException("MPJ output did not verify the requested configuration.");
            }
            return result;
        } catch (IllegalArgumentException failure) {
            throw new IOException("Unverified MPJ result: " + failure.getMessage(), failure);
        }
    }
}
