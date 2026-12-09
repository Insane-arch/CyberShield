package cybershield;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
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

    /** Verifies the encoded snapshot against the workload selected for the next MPI job. */
    public static Snapshot decode(byte[] encoded, Workload expected) throws IOException {
        int payloadBytes = HEADER_BYTES + expected.computers();
        if (encoded.length != payloadBytes + DIGEST_BYTES) {
            throw new IOException("Graph checkpoint length does not match the requested workload.");
        }
        var digest = sha256();
        digest.update(encoded, 0, payloadBytes);
        if (!MessageDigest.isEqual(digest.digest(), Arrays.copyOfRange(encoded, payloadBytes, encoded.length))) {
            throw new IOException("Graph checkpoint checksum mismatch.");
        }
        var payload = ByteBuffer.wrap(encoded, 0, payloadBytes);
        if (payload.getInt() != MAGIC || payload.getInt() != VERSION) {
            throw new IOException("Unsupported graph checkpoint format.");
        }
        if (payload.getInt() != expected.computers() || payload.getInt() != expected.stepLimit()
                || payload.getInt() != expected.scenario()) {
            throw new IOException("Graph checkpoint workload does not match computers, step limit and scenario.");
        }
        int step = payload.getInt();
        int convergence = payload.getInt();
        if (step < 0 || step > expected.stepLimit() || (convergence != 0 && convergence != 1)
                || (step == 0 && convergence == 1)) {
            throw new IOException("Invalid graph checkpoint step or convergence marker.");
        }
        int compromised = expectedCompromised(expected, step);
        if (convergence == 1 && compromised != expectedCompromised(expected, step - 1)) {
            throw new IOException("Graph checkpoint reports convergence at a step with changes.");
        }
        var values = new ArrayList<Integer>(expected.computers());
        for (int index = 0; index < expected.computers(); index++) {
            int state = payload.get();
            if (state != (index < compromised ? 1 : 0)) {
                throw new IOException("Invalid graph checkpoint state at computer " + (index + 1) + ".");
            }
            values.add(state);
        }
        return new Snapshot(expected, step, convergence == 1, values);
    }

    private static int expectedCompromised(Workload workload, int step) {
        return new DistributedBatch.Task(workload.computers(), step, workload.scenario()).expectedTotal();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is required by the Java platform.", failure);
        }
    }
}
