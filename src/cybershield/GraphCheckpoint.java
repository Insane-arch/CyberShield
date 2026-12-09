package cybershield;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Objects;

/** Portable checkpoint for one completed step of a synthetic chain simulation. */
public final class GraphCheckpoint {
    private static final int MAGIC = 0x43534743; // CSGC
    private static final int VERSION = 1;
    private static final int HEADER_BYTES = 7 * Integer.BYTES;
    private static final int DIGEST_BYTES = 32;

    public record Workload(int computers, int stepLimit, int scenario) {
        public Workload {
            new DistributedBatch.Task(computers, stepLimit, scenario);
        }
    }

    public record Snapshot(Workload workload, int completedSteps, boolean converged, List<Integer> state) {
        public Snapshot {
            Objects.requireNonNull(workload, "workload");
            state = List.copyOf(state);
            if (completedSteps < 0 || completedSteps > workload.stepLimit() || (completedSteps == 0 && converged)) {
                throw new IllegalArgumentException("Invalid completed graph step or convergence state.");
            }
            if (state.size() != workload.computers() || state.stream().anyMatch(flag -> flag != 0 && flag != 1)) {
                throw new IllegalArgumentException("A checkpoint requires one binary state per graph computer.");
            }
        }
    }

    private GraphCheckpoint() {
    }

    /** Encodes big-endian fields, one byte per computer, and a SHA-256 trailer. */
    public static byte[] encode(Snapshot snapshot) {
        Workload workload = snapshot.workload();
        int payloadBytes = HEADER_BYTES + workload.computers();
        var result = ByteBuffer.allocate(payloadBytes + DIGEST_BYTES);
        result.putInt(MAGIC).putInt(VERSION).putInt(workload.computers()).putInt(workload.stepLimit())
                .putInt(workload.scenario()).putInt(snapshot.completedSteps()).putInt(snapshot.converged() ? 1 : 0);
        for (int state : snapshot.state()) {
            result.put((byte) state);
        }
        var digest = sha256();
        digest.update(result.array(), 0, payloadBytes);
        result.put(digest.digest());
        return result.array();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is required by the Java platform.", failure);
        }
    }
}
