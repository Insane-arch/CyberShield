package cybershield;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/** Application-level restart for independent TCP simulations. */
public final class CheckpointedBatch {
    private static final int MAGIC = 0x43534350;
    private static final int VERSION = 1;
    private static final int DIGEST_BYTES = 32;
    private static final int MAX_TASKS = 100_000;
    private static final int HEADER_BYTES = 3 * Integer.BYTES + DIGEST_BYTES;
    private static final int PENDING = -1;

    public record Configuration(Path projectDirectory, int completedTasksPerSave, boolean resume) {
        public Configuration {
            projectDirectory = Objects.requireNonNull(projectDirectory, "projectDirectory").toAbsolutePath().normalize();
            if (completedTasksPerSave < 1 || completedTasksPerSave > MAX_TASKS) {
                throw new IllegalArgumentException("Use a checkpoint interval between 1 and " + MAX_TASKS + ".");
            }
        }

        public Path checkpointFile() {
            return projectDirectory.resolve("tasks.cscp");
        }
    }

    /** Uses the original one-based workload ID on both new and resumed runs. */
    public record Progress(int taskId, DistributedBatch.Status status, Integer compromisedCount,
            DistributedBatch.FailureKind failureKind, String error, boolean restored) {
    }

    private CheckpointedBatch() {
    }

    public static List<Progress> run(DistributedBatch.Request request, Configuration configuration,
            Consumer<Progress> onProgress) throws IOException, InterruptedException {
        Objects.requireNonNull(onProgress, "onProgress");
        List<DistributedBatch.Task> tasks = request.tasks();
        if (tasks.size() > MAX_TASKS) {
            throw new IllegalArgumentException("Checkpoint workload exceeds " + MAX_TASKS + " tasks.");
        }
        if (!Files.isDirectory(configuration.projectDirectory(), LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("The configured checkpoint directory must already exist.");
        }
        Path checkpoint = configuration.checkpointFile();
        Path lockFile = configuration.projectDirectory().resolve("tasks.cscp.lock");
        try (var channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS);
                var lock = channel.tryLock()) {
            if (lock == null) {
                throw new IOException("A batch already owns this checkpoint directory.");
            }
            byte[] fingerprint = fingerprint(tasks);
            int[] totals;
            if (configuration.resume()) {
                totals = load(checkpoint, tasks, fingerprint);
            } else {
                totals = new int[tasks.size()];
                Arrays.fill(totals, PENDING);
                save(checkpoint, fingerprint, totals, false);
            }
            return runPending(request, configuration, fingerprint, totals, onProgress);
        } catch (java.nio.channels.OverlappingFileLockException failure) {
            throw new IOException("A batch already owns this checkpoint directory.", failure);
        }
    }

    private static List<Progress> runPending(DistributedBatch.Request request, Configuration configuration,
            byte[] fingerprint, int[] totals, Consumer<Progress> onProgress)
            throws IOException, InterruptedException {
        var pending = new ArrayList<DistributedBatch.Task>();
        var originalIndexes = new ArrayList<Integer>();
        var results = new Progress[totals.length];
        for (int index = 0; index < totals.length; index++) {
            if (totals[index] == PENDING) {
                pending.add(request.tasks().get(index));
                originalIndexes.add(index);
            } else {
                var progress = new Progress(index + 1, DistributedBatch.Status.COMPLETED, totals[index], null, null, true);
                results[index] = progress;
                onProgress.accept(progress);
            }
        }
        int[] dirty = {0};
        if (!pending.isEmpty()) {
            try {
                DistributedBatch.run(new DistributedBatch.Request(pending, request.endpoints(), request.options()), result -> {
                    int pendingIndex = result.taskId() - 1;
                    if (pendingIndex < 0 || pendingIndex >= originalIndexes.size()) {
                        throw new IllegalStateException("Scheduler returned invalid pending task ID " + result.taskId() + ".");
                    }
                    int index = originalIndexes.get(pendingIndex);
                    if (results[index] != null) {
                        throw new IllegalStateException("Scheduler completed checkpoint task " + (index + 1) + " twice.");
                    }
                    if (result.status() == DistributedBatch.Status.COMPLETED) {
                        totals[index] = result.compromisedCount();
                        if (++dirty[0] == configuration.completedTasksPerSave()) {
                            try {
                                save(configuration.checkpointFile(), fingerprint, totals, true);
                                dirty[0] = 0;
                            } catch (IOException failure) {
                                throw new UncheckedIOException(failure);
                            }
                        }
                    }
                    var progress = new Progress(index + 1, result.status(), result.compromisedCount(),
                            result.failureKind(), result.error(), false);
                    results[index] = progress;
                    onProgress.accept(progress);
                });
            } catch (UncheckedIOException failure) {
                throw failure.getCause();
            }
        }
        if (dirty[0] > 0) {
            save(configuration.checkpointFile(), fingerprint, totals, true);
        }
        return List.of(results);
    }

    private static int[] load(Path checkpoint, List<DistributedBatch.Task> tasks, byte[] fingerprint)
            throws IOException {
        int payloadBytes = HEADER_BYTES + tasks.size() * Integer.BYTES;
        int fileBytes = payloadBytes + DIGEST_BYTES;
        byte[] encoded;
        if (!Files.isRegularFile(checkpoint, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Resume requires an existing checkpoint file.");
        }
        try (var input = Files.newInputStream(checkpoint, LinkOption.NOFOLLOW_LINKS)) {
            encoded = input.readNBytes(fileBytes + 1);
        }
        if (encoded.length != fileBytes) {
            throw new IOException("Checkpoint size does not match the workload.");
        }
        var digest = sha256();
        digest.update(encoded, 0, payloadBytes);
        if (!MessageDigest.isEqual(digest.digest(), Arrays.copyOfRange(encoded, payloadBytes, encoded.length))) {
            throw new IOException("Checkpoint integrity check failed.");
        }
        var payload = ByteBuffer.wrap(encoded, 0, payloadBytes);
        if (payload.getInt() != MAGIC || payload.getInt() != VERSION) {
            throw new IOException("Unsupported checkpoint schema.");
        }
        int declaredCount = payload.getInt();
        if (declaredCount != tasks.size()) {
            throw new IOException("Checkpoint task count " + declaredCount + " does not match " + tasks.size() + ".");
        }
        byte[] savedFingerprint = new byte[DIGEST_BYTES];
        payload.get(savedFingerprint);
        if (!MessageDigest.isEqual(fingerprint, savedFingerprint)) {
            throw new IOException("Checkpoint belongs to a different workload.");
        }
        int[] totals = new int[tasks.size()];
        for (int index = 0; index < totals.length; index++) {
            int total = payload.getInt();
            if (total != PENDING && total != tasks.get(index).expectedTotal()) {
                throw new IOException("Invalid saved result for task " + (index + 1) + ".");
            }
            totals[index] = total;
        }
        return totals;
    }

    private static void save(Path checkpoint, byte[] fingerprint, int[] totals, boolean replace) throws IOException {
        var payload = ByteBuffer.allocate(HEADER_BYTES + totals.length * Integer.BYTES);
        payload.putInt(MAGIC).putInt(VERSION).putInt(totals.length).put(fingerprint);
        for (int total : totals) {
            payload.putInt(total);
        }
        byte[] digest = sha256().digest(payload.array());
        Path temporary = Files.createTempFile(checkpoint.getParent(), "tasks-", ".tmp");
        try {
            try (var out = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                payload.flip();
                var checksum = ByteBuffer.wrap(digest);
                while (payload.hasRemaining()) {
                    out.write(payload);
                }
                while (checksum.hasRemaining()) {
                    out.write(checksum);
                }
                out.force(true);
            }
            if (replace) {
                Files.move(temporary, checkpoint, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(temporary, checkpoint);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static byte[] fingerprint(List<DistributedBatch.Task> tasks) {
        var digest = sha256();
        var tuple = ByteBuffer.allocate(3 * Integer.BYTES);
        for (var task : tasks) {
            tuple.clear();
            tuple.putInt(task.computers()).putInt(task.steps()).putInt(task.scenario());
            digest.update(tuple.array());
        }
        return digest.digest();
    }

    private static MessageDigest sha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is required by the Java platform.", failure);
        }
    }
}
