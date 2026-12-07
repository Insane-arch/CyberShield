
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
 * Provides reusable native process execution
 * with concurrent output and error capture.
 */
public final class NativeProcessExecutor {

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

        return builder.start();
    }

    /**
     * Executes an external process and captures
     * its standard output and standard error.
     *
     * Both streams are consumed concurrently
     * to prevent pipe-buffer blocking.
     *
     * This method waits for process completion
     * and must not run on the Swing event thread.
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

            // CyberShield native commands do not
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
