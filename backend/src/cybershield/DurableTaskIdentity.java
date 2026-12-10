package cybershield;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/** Identity of a task that can be retried independently of a TCP session. */
public record DurableTaskIdentity(UUID executionId, int slot, String workloadFingerprint) {
    private static final int CHAIN_WORKLOAD_V1 = 0x43535431;

    public DurableTaskIdentity {
        Objects.requireNonNull(executionId, "executionId");
        if (slot < 1 || workloadFingerprint == null || !workloadFingerprint.matches("[0-9a-f]{64}")) {
            throw new IllegalArgumentException("Use a positive task slot and a canonical SHA-256 workload fingerprint.");
        }
    }

    public static DurableTaskIdentity forTask(UUID executionId, int slot, DistributedBatch.Task task) {
        Objects.requireNonNull(task, "task");
        var fields = ByteBuffer.allocate(4 * Integer.BYTES).putInt(CHAIN_WORKLOAD_V1)
                .putInt(task.computers()).putInt(task.steps()).putInt(task.scenario()).array();
        try {
            return new DurableTaskIdentity(executionId, slot,
                    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(fields)));
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is required by the Java platform.", failure);
        }
    }

    public boolean matches(DistributedBatch.Task task) {
        return equals(forTask(executionId, slot, task));
    }
}
