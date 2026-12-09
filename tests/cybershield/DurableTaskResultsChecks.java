package cybershield;

import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.UUID;

public final class DurableTaskResultsChecks {
    public static void main(String[] args) throws Exception {
        var directory = Files.createTempDirectory("cybershield-result-store-");
        var task = new DistributedBatch.Task(19, 12, 0);
        var identity = DurableTaskIdentity.forTask(new UUID(12, 19), 8, task);
        var complete = new DurableTaskResults.Completed(identity, task, 13);
        var storage = new DurableTaskResults(directory);
        try {
            storage.save(complete);
            byte[] contents = Files.readAllBytes(storage.path(identity));
            if (!DurableTaskResults.decode(contents).equals(complete)) {
                throw new AssertionError("Durable storage changed the result.");
            }
            rejects(() -> storage.save(complete));
            rejects(() -> DurableTaskResults.decode(Arrays.copyOf(contents, contents.length - 1)));
            contents[6] ^= 1;
            rejects(() -> DurableTaskResults.decode(contents));
            rejects(() -> new DurableTaskResults.Completed(identity, task, 12));
        } finally {
            Files.deleteIfExists(storage.path(identity));
            Files.delete(directory);
        }
        System.out.println("PASS: bounded durable result storage and content validation");
    }

    @FunctionalInterface
    private interface Check { void run() throws IOException; }

    private static void rejects(Check test) throws IOException {
        try {
            test.run();
        } catch (IOException | IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Invalid durable result was accepted.");
    }
}
