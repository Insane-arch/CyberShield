package cybershield;

import java.util.Objects;

/** Versioned lifecycle record emitted by an MPI graph rank. */
public record MpjRankEvent(int rank, Phase phase, int completedSteps) {
    private static final String PREFIX = "CS_GRAPH_EVENT_V1 ";

    public enum Phase { STARTED, RESTORED, PROGRESS, COMPLETED, CHECKPOINTED, FAILED }

    public MpjRankEvent {
        Objects.requireNonNull(phase, "phase");
        if (rank < 0 || rank >= 12 || completedSteps < 0 || completedSteps > 1000
                || (phase == Phase.STARTED && completedSteps != 0)) {
            throw new IllegalArgumentException("Invalid MPI graph rank event.");
        }
    }

    public String protocolLine() {
        return PREFIX + rank + " " + phase + " " + completedSteps;
    }

    public static boolean isEvent(String line) {
        return line.startsWith(PREFIX);
    }

    public static MpjRankEvent parse(String line) {
        if (!isEvent(line)) {
            throw new IllegalArgumentException("Expected a versioned MPI graph rank event.");
        }
        String[] fields = line.substring(PREFIX.length()).split(" ", -1);
        if (fields.length != 3) {
            throw new IllegalArgumentException("Invalid MPI graph rank event field count.");
        }
        return new MpjRankEvent(Integer.parseInt(fields[0]), Phase.valueOf(fields[1]), Integer.parseInt(fields[2]));
    }
}
