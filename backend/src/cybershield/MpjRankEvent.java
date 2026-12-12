package cybershield;

import java.util.Objects;
import java.util.ArrayList;
import java.util.List;

/** Versioned lifecycle record emitted by an MPI graph rank. */
public record MpjRankEvent(int rank, Phase phase, int completedSteps) {
    private static final String PREFIX = "CS_GRAPH_EVENT_V1 ";
    public static final int PROGRESS_STEP_GAP = 100;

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
        return line.startsWith("CS_GRAPH_EVENT_");
    }

    public static MpjRankEvent parse(String line) {
        if (!line.startsWith(PREFIX)) {
            throw new IllegalArgumentException("Expected a versioned MPI graph rank event.");
        }
        String[] fields = line.substring(PREFIX.length()).split(" ", -1);
        if (fields.length != 3) {
            throw new IllegalArgumentException("Invalid MPI graph rank event field count.");
        }
        var event = new MpjRankEvent(Integer.parseInt(fields[0]), Phase.valueOf(fields[1]), Integer.parseInt(fields[2]));
        if (!event.protocolLine().equals(line)) {
            throw new IllegalArgumentException("Non-canonical MPI graph rank event.");
        }
        return event;
    }

    static boolean reportsFailure(String line) {
        if (!line.startsWith(PREFIX) || !line.contains(" FAILED ")) {
            return false;
        }
        try {
            return parse(line).phase() == Phase.FAILED;
        } catch (IllegalArgumentException malformed) {
            return false;
        }
    }

    static void verifyCompleted(List<MpjRankEvent> events, int ranks, int startingStep, int finalStep, boolean resumed) {
        var byRank = new ArrayList<List<MpjRankEvent>>(ranks);
        for (int rank = 0; rank < ranks; rank++) {
            byRank.add(new ArrayList<>());
        }
        for (var event : events) {
            if (event.rank() >= ranks) {
                throw new IllegalArgumentException("Unexpected graph event rank " + event.rank() + ".");
            }
            byRank.get(event.rank()).add(event);
        }
        for (int rank = 0; rank < ranks; rank++) {
            verifyRank(byRank.get(rank), rank, startingStep, finalStep, resumed);
        }
    }

    private static void verifyRank(List<MpjRankEvent> events, int rank, int startingStep, int finalStep, boolean resumed) {
        int firstProgress = resumed ? 2 : 1;
        if (events.size() <= firstProgress || !events.getFirst().equals(new MpjRankEvent(rank, Phase.STARTED, 0))
                || !events.getLast().equals(new MpjRankEvent(rank, Phase.COMPLETED, finalStep))) {
            throw new IllegalArgumentException("Missing start or completion event for graph rank " + rank + ".");
        }
        if (resumed && !events.get(1).equals(new MpjRankEvent(rank, Phase.RESTORED, startingStep))) {
            throw new IllegalArgumentException("Missing restored step event for graph rank " + rank + ".");
        }
        int previous = startingStep;
        for (var event : events.subList(firstProgress, events.size() - 1)) {
            if (event.phase() != Phase.PROGRESS || event.completedSteps() - previous < PROGRESS_STEP_GAP
                    || event.completedSteps() > finalStep) {
                throw new IllegalArgumentException("Out-of-order or invalid progress for graph rank " + rank + ".");
            }
            previous = event.completedSteps();
        }
    }
}
