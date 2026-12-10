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
        var storage = new DurableTaskResults(directory, 2);
        var interruptedWrite = directory.resolve(".result-519.pending");
        var secondSlot = DurableTaskIdentity.forTask(identity.executionId(), 31, task);
        try {
            Files.write(interruptedWrite, new byte[] {1, 2, 3});
            if (storage.findSlot(identity).isPresent()) {
                throw new AssertionError("An unseen slot was reported as completed.");
            }
            var calls = new java.util.concurrent.atomic.AtomicInteger();
            DurableTaskResults.Simulation simulate = () -> {
                calls.incrementAndGet();
                return task.expectedTotal();
            };
            var first = storage.resolve(identity, task, simulate);
            var second = storage.resolve(identity, task, simulate);
            var restarted = new DurableTaskResults(directory).resolve(identity, task, simulate);
            if (first.reused() || !second.reused() || !restarted.reused() || calls.get() != 1
                    || first.compromised() != second.compromised() || first.compromised() != restarted.compromised()) {
                throw new AssertionError("Durable retry recomputed or altered a completed result.");
            }
            storage.resolve(secondSlot, task, simulate);
            try {
                storage.resolve(DurableTaskIdentity.forTask(identity.executionId(), 32, task), task, simulate);
                throw new AssertionError("Durable store exceeded its capacity.");
            } catch (DurableTaskResults.CapacityReached expected) {
                if (calls.get() != 2 || !storage.resolve(identity, task, simulate).reused()
                        || Files.exists(interruptedWrite)) {
                    throw new AssertionError("Capacity discarded valid records or stranded an old staging file.");
                }
            }
            byte[] contents = Files.readAllBytes(storage.path(identity));
            var competing = new DistributedBatch.Task(19, 11, 0);
            var conflictingId = DurableTaskIdentity.forTask(identity.executionId(), identity.slot(), competing);
            try {
                storage.resolve(conflictingId, competing, simulate);
                throw new AssertionError("Conflicting durable slot was accepted.");
            } catch (DurableTaskResults.SlotConflict expected) {
                if (calls.get() != 2 || !Arrays.equals(contents, Files.readAllBytes(storage.path(identity)))) {
                    throw new AssertionError("Durable conflict ran the simulation or replaced saved data.");
                }
            }
            if (!DurableTaskResults.decode(contents).equals(complete)) {
                throw new AssertionError("Durable storage changed the result.");
            }
            if (!storage.findSlot(identity).orElseThrow().equals(complete)
                    || storage.findSlot(DurableTaskIdentity.forTask(identity.executionId(), 9, task)).isPresent()) {
                throw new AssertionError("Durable lookup matched the wrong slot.");
            }
            rejects(() -> storage.save(complete));
            rejects(() -> DurableTaskResults.decode(Arrays.copyOf(contents, contents.length - 1)));
            contents[6] ^= 1;
            rejects(() -> DurableTaskResults.decode(contents));
            Files.write(storage.path(identity), contents);
            rejects(() -> storage.findSlot(identity));
            var different = DurableTaskIdentity.forTask(identity.executionId(), 9, task);
            Files.write(storage.path(identity), DurableTaskResults.encode(new DurableTaskResults.Completed(different, task, 13)));
            rejects(() -> storage.findSlot(identity));
            rejects(() -> new DurableTaskResults.Completed(identity, task, 12));
        } finally {
            Files.deleteIfExists(storage.path(identity));
            Files.deleteIfExists(storage.path(secondSlot));
            Files.deleteIfExists(directory.resolve(DurableTaskResults.LOCK_FILE));
            Files.deleteIfExists(interruptedWrite);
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
