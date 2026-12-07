
package cybershield;

import java.io.IOException;
import java.io.InputStream;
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

/**
 * CyberShield - Native Process Execution Service
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Provides reusable native process execution,
 * concurrent output capture and structured
 * execution failure handling.
 */
public final class NativeProcessExecutor {

    private static final int MAX_ERROR_MESSAGE_LENGTH = 500;

    /**
     * Represents a native process that completed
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
     * Executes an external process and captures
     * its standard output and standard error.
     *
     * Nonzero exit codes are returned in the
     * structured result instead of throwing
     * an execution failure exception.
     *
     * This method must not run on the Swing
     * event dispatch thread.
     */
    public NativeProcessResult execute(
            List<String> command,
            Path workingDirectory
    ) throws IOException, InterruptedException {

        List<String> arguments = List.copyOf(command);

        long startedAt = System.nanoTime();

        Process process = start(
                arguments,
                workingDirectory
        );

        ExecutorService readers =
                Executors.newFixedThreadPool(2);

        try {

            Future<String> outputFuture =
                    readers.submit(() ->
                            readStream(
                                    process.getInputStream()
                            )
                    );

            Future<String> errorFuture =
                    readers.submit(() ->
                            readStream(
                                    process.getErrorStream()
                            )
                    );

            // Native CyberShield commands do not
            // require interactive keyboard input.
            process.getOutputStream().close();

            int exitCode = process.waitFor();

            String standardOutput =
                    awaitOutput(outputFuture);

            String standardError =
                    awaitOutput(errorFuture);

            Duration duration = Duration.ofNanos(
                    System.nanoTime() - startedAt
            );

            return new NativeProcessResult(
                    arguments,
                    standardOutput,
                    standardError,
                    exitCode,
                    duration
            );

        } finally {

            if (process.isAlive()) {

                process.destroyForcibly();
            }

            readers.shutdownNow();
        }
    }

    /**
     * Executes a native process and requires
     * successful completion.
     *
     * A nonzero exit code produces a structured
     * exception containing the complete result.
     */
    public NativeProcessResult executeChecked(
            List<String> command,
            Path workingDirectory
    ) throws IOException, InterruptedException {

        NativeProcessResult result = execute(
                command,
                workingDirectory
        );

        if (!result.isSuccessful()) {

            throw new NativeProcessException(result);
        }

        return result;
    }

    /**
     * Builds a concise failure message suitable
     * for display inside the graphical interface.
     *
     * Complete output remains available through
     * the original process result.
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
            InputStream stream
    ) throws IOException {

        try (InputStream input = stream) {

            return new String(
                    input.readAllBytes(),
                    StandardCharsets.UTF_8
            );
        }
    }

    /**
     * Retrieves asynchronously captured output
     * while preserving underlying I/O failures.
     */
    private String awaitOutput(
            Future<String> future
    ) throws IOException, InterruptedException {

        try {

            return future.get();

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
