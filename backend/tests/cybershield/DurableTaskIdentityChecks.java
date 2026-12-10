package cybershield;

import java.util.UUID;

public final class DurableTaskIdentityChecks {
    public static void main(String[] args) {
        var execution = UUID.fromString("6a40b209-085e-4e40-a91c-9e10a63b2643");
        var task = new DistributedBatch.Task(19, 12, 0);
        var identity = DurableTaskIdentity.forTask(execution, 8, task);
        if (!identity.matches(new DistributedBatch.Task(19, 12, 0))
                || identity.matches(new DistributedBatch.Task(20, 12, 0))
                || identity.matches(new DistributedBatch.Task(19, 13, 0))
                || identity.matches(new DistributedBatch.Task(19, 12, 1))
                || identity.equals(DurableTaskIdentity.forTask(execution, 9, task))
                || identity.equals(DurableTaskIdentity.forTask(new UUID(0, 1), 8, task))) {
            throw new AssertionError("Durable identity omitted or changed an execution or workload field.");
        }
        try {
            new DurableTaskIdentity(execution, 0, identity.workloadFingerprint());
            throw new AssertionError("Zero-based durable slot was accepted.");
        } catch (IllegalArgumentException expected) {
            System.out.println("PASS: Stable durable execution identity and workload fingerprint");
        }
    }
}
