package cybershield;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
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
        check(GraphCheckpoint.decode(encoded, workload).equals(snapshot), "Checkpoint did not round trip");
        rejects(Arrays.copyOf(encoded, encoded.length - 1), workload, "length");
        rejects(encoded, new GraphCheckpoint.Workload(5, 7, 0), "workload");
        byte[] corrupt = encoded.clone();
        corrupt[corrupt.length - 1] ^= 1;
        rejects(corrupt, workload, "checksum");
        byte[] version = encoded.clone();
        ByteBuffer.wrap(version).putInt(Integer.BYTES, 2);
        int digestOffset = encoded.length - 32;
        byte[] newDigest = MessageDigest.getInstance("SHA-256").digest(Arrays.copyOf(version, digestOffset));
        System.arraycopy(newDigest, 0, version, digestOffset, newDigest.length);
        rejects(version, workload, "Unsupported graph checkpoint format");
        rejects(GraphCheckpoint.encode(new GraphCheckpoint.Snapshot(workload, 1, false, List.of(1, 0, 1, 0, 0))),
                workload, "state at computer 2");
        rejects(GraphCheckpoint.encode(new GraphCheckpoint.Snapshot(workload, 1, true, snapshot.state())),
                workload, "convergence at a step with changes");
        verifyPublication(snapshot);
        System.out.println("PASS: Graph checkpoint format, validation and atomic publication.");
    }

    private static void verifyPublication(GraphCheckpoint.Snapshot snapshot) throws Exception {
        var directory = Files.createTempDirectory("cybershield-graph-checkpoint-");
        var checkpoint = directory.resolve("graph.csgc");
        try {
            Files.writeString(checkpoint, "unrelated contents");
            try {
                GraphCheckpoint.write(checkpoint, snapshot);
                throw new AssertionError("Replaced an unrelated file.");
            } catch (IOException expected) {
                check(Files.readString(checkpoint).equals("unrelated contents"), "Unrelated file changed");
            }
            Files.delete(checkpoint);
            GraphCheckpoint.write(checkpoint, snapshot);
            check(GraphCheckpoint.read(checkpoint, snapshot.workload()).equals(snapshot), "Cannot read published state");
            var newer = new GraphCheckpoint.Snapshot(snapshot.workload(), 2, false, List.of(1, 1, 1, 0, 0));
            GraphCheckpoint.write(checkpoint, newer);
            try {
                GraphCheckpoint.write(checkpoint, snapshot);
                throw new AssertionError("Replaced a newer checkpoint with older state.");
            } catch (IOException expected) {
                check(expected.getMessage().contains("newer"), "Wrong checkpoint replacement diagnostic");
            }
            check(GraphCheckpoint.read(checkpoint, newer.workload()).equals(newer), "Newer snapshot changed");
        } finally {
            Files.deleteIfExists(checkpoint);
            Files.deleteIfExists(directory.resolve("graph.csgc.lock"));
            Files.delete(directory);
        }
    }

    private static void rejects(byte[] bytes, GraphCheckpoint.Workload workload, String diagnostic) throws Exception {
        try {
            GraphCheckpoint.decode(bytes, workload);
            throw new AssertionError("Accepted invalid checkpoint bytes.");
        } catch (IOException expected) {
            check(expected.getMessage().contains(diagnostic), "Wrong checkpoint diagnostic: " + expected);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
