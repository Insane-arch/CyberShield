package cybershield;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class GraphCheckpointChecks {
    public static void main(String[] args) throws Exception {
        var workload = new GraphCheckpoint.Workload(5, 8, 0);
        var values = new ArrayList<>(List.of(1, 1, 0, 0, 0));
        var snapshot = new GraphCheckpoint.Snapshot(workload, 1, false, values);
        values.set(0, 0);
        byte[] encoded = GraphCheckpoint.encode(snapshot);
        var payload = ByteBuffer.wrap(encoded);
        check(payload.getInt() == 0x43534743 && payload.getInt() == 1, "Wrong format identifier");
        check(payload.getInt() == 5 && payload.getInt() == 8 && payload.getInt() == 0
                && payload.getInt() == 1 && payload.getInt() == 0, "Wrong checkpoint metadata");
        byte[] flags = new byte[5];
        payload.get(flags);
        check(Arrays.equals(flags, new byte[] {1, 1, 0, 0, 0}), "Graph flags changed or were out of order");
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(Arrays.copyOf(encoded, payload.position()));
        check(Arrays.equals(digest, Arrays.copyOfRange(encoded, payload.position(), encoded.length)),
                "Digest does not cover the complete checkpoint payload");
        System.out.println("PASS: Graph checkpoint format, immutable state and payload digest.");
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
