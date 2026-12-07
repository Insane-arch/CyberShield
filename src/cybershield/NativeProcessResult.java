
package cybershield;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

/**
 * CyberShield - Native Process Result Model
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 *
 * Immutable representation of a completed
 * native process execution.
 */
public final class NativeProcessResult {

    private final List<String> command;

    private final String standardOutput;

    private final String standardError;

    private final int exitCode;

    private final Duration duration;

    public NativeProcessResult(
            List<String> command,
            String standardOutput,
            String standardError,
            int exitCode,
            Duration duration
    ) {

        this.command = List.copyOf(
                Objects.requireNonNull(
                        command,
                        "Command must not be null."
                )
        );

        if (this.command.isEmpty()) {

            throw new IllegalArgumentException(
                    "Command must not be empty."
            );
        }

        if (this.command.get(0).isBlank()) {

            throw new IllegalArgumentException(
                    "Executable must not be blank."
            );
        }

        this.standardOutput = Objects.requireNonNull(
                standardOutput,
                "Standard output must not be null."
        );

        this.standardError = Objects.requireNonNull(
                standardError,
                "Standard error must not be null."
        );

        this.duration = Objects.requireNonNull(
                duration,
                "Execution duration must not be null."
        );

        if (duration.isNegative()) {

            throw new IllegalArgumentException(
                    "Execution duration must not be negative."
            );
        }

        this.exitCode = exitCode;
    }

    public List<String> getCommand() {

        return command;
    }

    public String getStandardOutput() {

        return standardOutput;
    }

    public String getStandardError() {

        return standardError;
    }

    public int getExitCode() {

        return exitCode;
    }

    public Duration getDuration() {

        return duration;
    }

    public double getDurationMilliseconds() {

        return duration.getSeconds() * 1000.0
                + duration.getNano() / 1_000_000.0;
    }

    public boolean isSuccessful() {

        return exitCode == 0;
    }

    public boolean hasStandardOutput() {

        return !standardOutput.isBlank();
    }

    public boolean hasStandardError() {

        return !standardError.isBlank();
    }

    public List<String> getOutputLines() {

        return standardOutput.lines().toList();
    }

    public List<String> getErrorLines() {

        return standardError.lines().toList();
    }

    @Override
    public String toString() {

        return "NativeProcessResult{" +
                "command=" + command +
                ", exitCode=" + exitCode +
                ", durationMs=" +
                getDurationMilliseconds() +
                ", successful=" + isSuccessful() +
                '}';
    }
}
