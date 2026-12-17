
package cybershield;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.function.Consumer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * CyberShield - Native Process Execution Service
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Provides reusable native process execution,
 * concurrent output capture, structured failure
 * handling and configurable execution timeouts.
 */
public final class NativeProcessExecutor {
    private final java.util.Map<String, String> environment;

    public NativeProcessExecutor() {
        this(java.util.Map.of());
    }

    NativeProcessExecutor(java.util.Map<String, String> environment) {
        this.environment = java.util.Map.copyOf(environment);
    }


    public static final Duration DEFAULT_TIMEOUT =
            Duration.ofMinutes(5);

    public static final Duration MAXIMUM_TIMEOUT =
            Duration.ofHours(24);

    private static final int MAX_ERROR_MESSAGE_LENGTH = 500;

    /**
     * Represents a completed native process
     * with an unsuccessful exit code.
     */
    public static final class NativeProcessException
            extends IOException {

        private static final long serialVersionUID = 1L;

        private final NativeProcessResult result;

        private NativeProcessException(
                NativeProcessResult result
        ) {

            super(buildFailureMessage(result));

            this.result = result;
        }

        public NativeProcessResult getResult() {

            return result;
        }

        public int getExitCode() {

            return result.getExitCode();
        }

        public String getStandardOutput() {

            return result.getStandardOutput();
        }

        public String getStandardError() {

            return result.getStandardError();
        }
    }

    /**
     * Represents a native process that did not
     * complete within its configured timeout.
     */
    public static final class NativeProcessTimeoutException
            extends IOException {

        private static final long serialVersionUID = 1L;

        private final List<String> command;

        private final Duration timeout;

        private NativeProcessTimeoutException(
                List<String> command,
                Duration timeout,
                Throwable cause
        ) {

            super(
                    "Native process timed out after "
                            + timeout.toMillis()
                            + " milliseconds."
                            + System.lineSeparator()
                            + "Executable: "
                            + command.get(0),
                    cause
            );

            this.command = List.copyOf(command);

            this.timeout = timeout;
        }

        public List<String> getCommand() {

            return command;
        }

        public Duration getTimeout() {

            return timeout;
        }
    }

    /**
     * Starts an external process.
     *
     * The caller is responsible for consuming
     * output and managing process termination.
     */
    public Process start(
            List<String> command,
            Path workingDirectory
    ) throws IOException {

        Objects.requireNonNull(
                command,
                "Command must not be null."
        );

        Objects.requireNonNull(
                workingDirectory,
                "Working directory must not be null."
        );

        List<String> arguments = List.copyOf(command);

        if (arguments.isEmpty()) {

            throw new IllegalArgumentException(
                    "Command must contain an executable."
            );
        }

        if (arguments.get(0).isBlank()) {

            throw new IllegalArgumentException(
                    "Executable must not be blank."
            );
        }

        Path directory = workingDirectory
                .toAbsolutePath()
                .normalize();

        if (!Files.isDirectory(directory)) {

            throw new IllegalArgumentException(
                    "Working directory does not exist: "
                            + directory
            );
        }

        ProcessBuilder builder =
                new ProcessBuilder(arguments);

        builder.directory(directory.toFile());
        builder.environment().putAll(environment);

        builder.redirectErrorStream(false);

        try {

            return builder.start();

        } catch (IOException exception) {

            throw new IOException(
                    "Unable to start native process: "
                            + arguments.get(0)
                            + System.lineSeparator()
                            + "Working directory: "
                            + directory
                            + System.lineSeparator()
                            + "Reason: "
                            + exception.getMessage(),
                    exception
            );
        }
    }

    /**
     * Executes a native process using the
     * default execution timeout.
     */
    public NativeProcessResult execute(
            List<String> command,
            Path workingDirectory
    ) throws IOException, InterruptedException {

        return execute(
                command,
                workingDirectory,
                DEFAULT_TIMEOUT
        );
    }

    /**
     * Executes a native process using a custom
     * timeout for execution and output capture.
     *
     * Both output streams are consumed
     * concurrently.
     *
     * This method must not run on the Swing
     * event dispatch thread.
     */
    public NativeProcessResult execute(
            List<String> command,
            Path workingDirectory,
            Duration timeout
    ) throws IOException, InterruptedException {

                return execute(command, workingDirectory, timeout, null);
    }

    /** The optional output observer runs on the stdout reader thread as text becomes available. */
    private NativeProcessResult execute(List<String> command, Path workingDirectory,
                                        Duration timeout, Consumer<String> outputObserver)
            throws IOException, InterruptedException {

        validateTimeout(timeout);

        List<String> arguments = List.copyOf(command);

        long timeoutNanos = timeout.toNanos();

        long startedAt = System.nanoTime();

        Process process = start(
                arguments,
                workingDirectory
        );

        ExecutorService readers =
                Executors.newFixedThreadPool(
                        2,
                        task -> {

                            Thread thread = new Thread(
                                    task,
                                    "CyberShield-ProcessReader"
                            );

                            thread.setDaemon(true);

                            return thread;
                        }
                );

        boolean completed = false;

        try {

            Future<String> outputFuture =
                    readers.submit(() ->
                            readStream(
                                    process.getInputStream(), outputObserver
                            )
                    );

            Future<String> errorFuture =
                    readers.submit(() ->
                            readStream(
                                    process.getErrorStream(), null
                            )
                    );

            // CyberShield commands do not require
            // interactive keyboard input.
            process.getOutputStream().close();

            boolean finished = process.waitFor(
                    remainingNanos(
                            startedAt,
                            timeoutNanos
                    ),
                    TimeUnit.NANOSECONDS
            );

            if (!finished) {

                throw new TimeoutException(
                        "Native process execution exceeded timeout."
                );
            }

            int exitCode = process.exitValue();

            String standardOutput = awaitOutput(
                    outputFuture,
                    startedAt,
                    timeoutNanos
            );

            String standardError = awaitOutput(
                    errorFuture,
                    startedAt,
                    timeoutNanos
            );

            Duration duration = Duration.ofNanos(
                    System.nanoTime() - startedAt
            );

            NativeProcessResult result =
                    new NativeProcessResult(
                            arguments,
                            standardOutput,
                            standardError,
                            exitCode,
                            duration
                    );

            completed = true;

            return result;

        } catch (TimeoutException exception) {

            throw new NativeProcessTimeoutException(
                    arguments,
                    timeout,
                    exception
            );

        } finally {

            if (!completed) {

                terminateProcessTree(process);
            }

            readers.shutdownNow();
        }
    }

    /**
     * Executes a native process using the default
     * timeout and requires successful completion.
     */
    public NativeProcessResult executeChecked(
            List<String> command,
            Path workingDirectory
    ) throws IOException, InterruptedException {

        return executeChecked(
                command,
                workingDirectory,
                DEFAULT_TIMEOUT
        );
    }

    /**
     * Executes a native process using a custom
     * timeout and requires exit code zero.
     */
    public NativeProcessResult executeChecked(
            List<String> command,
            Path workingDirectory,
            Duration timeout
    ) throws IOException, InterruptedException {

        return executeChecked(command, workingDirectory, timeout, null);
    }

    public NativeProcessResult executeChecked(List<String> command, Path workingDirectory,
                                              Duration timeout, Consumer<String> outputObserver)
            throws IOException, InterruptedException {
        NativeProcessResult result = execute(command, workingDirectory, timeout, outputObserver);

        if (!result.isSuccessful()) {

            throw new NativeProcessException(result);
        }

        return result;
    }

    /**
     * Validates the configured timeout.
     */
    private static void validateTimeout(
            Duration timeout
    ) {

        Objects.requireNonNull(
                timeout,
                "Execution timeout must not be null."
        );

        if (timeout.isZero() || timeout.isNegative()) {

            throw new IllegalArgumentException(
                    "Execution timeout must be positive."
            );
        }

        if (timeout.compareTo(MAXIMUM_TIMEOUT) > 0) {

            throw new IllegalArgumentException(
                    "Execution timeout must not exceed 24 hours."
            );
        }
    }

    /**
     * Calculates the remaining execution budget
     * using the monotonic system clock.
     */
    private static long remainingNanos(
            long startedAt,
            long timeoutNanos
    ) throws TimeoutException {

        long elapsed =
                System.nanoTime() - startedAt;

        long remaining =
                timeoutNanos - elapsed;

        if (remaining <= 0) {

            throw new TimeoutException(
                    "Execution time budget exhausted."
            );
        }

        return remaining;
    }

    /**
     * Attempts to terminate the native process
     * and its discoverable child processes.
     */
    private static void terminateProcessTree(
            Process process
    ) {

        List<ProcessHandle> descendants =
                process.toHandle()
                        .descendants()
                        .toList();

        for (int index = descendants.size() - 1;
             index >= 0;
             index--) {

            ProcessHandle child =
                    descendants.get(index);

            if (child.isAlive()) {

                child.destroyForcibly();
            }
        }

        if (process.isAlive()) {

            process.destroyForcibly();
        }
    }

    /**
     * Builds a concise failure diagnostic while
     * preserving the complete original result.
     */
    private static String buildFailureMessage(
            NativeProcessResult result
    ) {

        String details = result.getStandardError();

        if (details.isBlank()) {

            details = result.getStandardOutput();
        }

        if (details.isBlank()) {

            details = "No diagnostic output was provided.";
        }

        details = details.strip();

        if (details.length() > MAX_ERROR_MESSAGE_LENGTH) {

            details = details.substring(
                    0,
                    MAX_ERROR_MESSAGE_LENGTH
            ) + "...";
        }

        return "Native process failed with exit code "
                + result.getExitCode()
                + "."
                + System.lineSeparator()
                + "Executable: "
                + result.getCommand().get(0)
                + System.lineSeparator()
                + details;
    }

    /**
     * Reads a complete process output stream.
     */
    private String readStream(
            InputStream stream, Consumer<String> observer
    ) throws IOException {
        if (observer == null) {
            try (InputStream input = stream) {
                return new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var output = new StringBuilder();
            char[] buffer = new char[2048];
            int length;
            while ((length = reader.read(buffer)) != -1) {
                String chunk = new String(buffer, 0, length);
                output.append(chunk);
                observer.accept(chunk);
            }
            return output.toString();
        }
    }

    /**
     * Retrieves asynchronously captured output
     * within the remaining execution budget.
     */
    private String awaitOutput(
            Future<String> future,
            long startedAt,
            long timeoutNanos
    ) throws IOException,
            InterruptedException,
            TimeoutException {

        try {

            return future.get(
                    remainingNanos(
                            startedAt,
                            timeoutNanos
                    ),
                    TimeUnit.NANOSECONDS
            );

        } catch (ExecutionException exception) {

            Throwable cause = exception.getCause();

            if (cause instanceof IOException ioException) {

                throw ioException;
            }

            throw new IOException(
                    "Failed to capture native process output.",
                    cause
            );
        }
    }
}
