
package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * CyberShield - Native Process Execution Service
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Provides a reusable foundation for executing
 * native CUDA applications and external scripts.
 */
public final class NativeProcessExecutor {

    /**
     * Starts an external process in the specified
     * working directory.
     *
     * Commands are passed directly to ProcessBuilder
     * without requiring an intermediate command shell.
     *
     * The caller is responsible for consuming output,
     * monitoring execution and managing termination.
     *
     * @param command executable and arguments
     * @param workingDirectory process working directory
     * @return started native process
     * @throws IOException if execution cannot start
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
}
