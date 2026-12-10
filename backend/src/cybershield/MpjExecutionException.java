package cybershield;

import java.io.IOException;
import java.util.List;
import java.util.OptionalInt;

/** Structured failure from a local MPJ launch, output capture or result verification. */
public final class MpjExecutionException extends IOException {
    private static final long serialVersionUID = 1L;

    public enum Reason {
        START_FAILED, PROCESS_TIMEOUT, EXIT_FAILURE, OUTPUT_TIMEOUT, OUTPUT_FAILURE,
        OBSERVER_FAILURE, RANK_FAILURE, INVALID_RESULT
    }

    private final Reason reason;
    private final String program;
    private final Integer exitCode;
    private final List<String> output;
    private final MpjOutputStats outputStats;

    MpjExecutionException(Reason reason, String program, String message, Throwable cause) {
        this(reason, program, null, message, cause, List.of(), MpjOutputStats.NONE);
    }

    MpjExecutionException(Reason reason, String program, Integer exitCode, String message, Throwable cause,
            List<String> output, MpjOutputStats outputStats) {
        super(message, cause);
        this.reason = reason;
        this.program = program;
        this.exitCode = exitCode;
        this.output = List.copyOf(output);
        this.outputStats = outputStats;
    }

    public Reason reason() {
        return reason;
    }

    public String program() {
        return program;
    }

    public OptionalInt exitCode() {
        return exitCode == null ? OptionalInt.empty() : OptionalInt.of(exitCode);
    }

    public List<String> output() {
        return output;
    }

    public MpjOutputStats outputStats() {
        return outputStats;
    }
}
