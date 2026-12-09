package cybershield;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.Optional;
import java.util.UUID;

/** Worker-owned storage for completed independent chain tasks. */
final class DurableTaskResults {
    private static final int MAGIC = 0x43534431;
    private static final int DATA_BYTES = 10 * Integer.BYTES;
    private static final int DIGEST_BYTES = 32;
    static final int RECORD_BYTES = DATA_BYTES + DIGEST_BYTES;
    static final String LOCK_FILE = ".results.lock";
    private static final Object PUBLICATION_LOCK = new Object();
    private static final int DEFAULT_MAXIMUM_RECORDS = 10_000;
    private final Path directory;
    private final int maximumRecords;

    record Completed(DurableTaskIdentity identity, DistributedBatch.Task task, int compromised) {
        Completed {
            if (identity == null || task == null || !identity.matches(task) || compromised != task.expectedTotal()) {
                throw new IllegalArgumentException("Durable result does not match the verified task workload.");
            }
        }
    }

    record Resolution(int compromised, boolean reused) {
    }

    static final class SlotConflict extends IOException {
        private static final long serialVersionUID = 1L;

        SlotConflict() {
            super("The durable task slot already stores another workload.");
        }
    }

    static final class CapacityReached extends IOException {
        private static final long serialVersionUID = 1L;

        CapacityReached() {
            super("Durable task storage is full.");
        }
    }

    @FunctionalInterface
    interface Simulation {
        int run() throws IOException;
    }

    DurableTaskResults(Path directory) throws IOException {
        this(directory, DEFAULT_MAXIMUM_RECORDS);
    }

    DurableTaskResults(Path directory, int maximumRecords) throws IOException {
        if (maximumRecords < 1 || maximumRecords > 1_000_000) {
            throw new IllegalArgumentException("Use 1 to 1000000 durable result records.");
        }
        if (directory == null || !Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Durable results require an existing worker-owned directory.");
        }
        this.directory = directory.toRealPath();
        this.maximumRecords = maximumRecords;
    }

    Path path(DurableTaskIdentity identity) {
        return directory.resolve(identity.executionId() + "-" + identity.slot() + ".result");
    }

    void save(Completed result) throws IOException {
        synchronized (PUBLICATION_LOCK) {
            try (var channel = FileChannel.open(directory.resolve(LOCK_FILE), StandardOpenOption.CREATE,
                    StandardOpenOption.WRITE, LinkOption.NOFOLLOW_LINKS); var ignored = channel.lock()) {
                Path target = path(result.identity());
                if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                    throw new FileAlreadyExistsException(target.toString());
                }
                removeAbandonedStaging();
                if (atCapacity()) {
                    throw new CapacityReached();
                }
                Path staging = Files.createTempFile(directory, ".result-", ".pending");
                try {
                    try (var file = FileChannel.open(staging, StandardOpenOption.WRITE)) {
                        var bytes = ByteBuffer.wrap(encode(result));
                        while (bytes.hasRemaining()) {
                            file.write(bytes);
                        }
                        file.force(true);
                    }
                    Files.move(staging, target, StandardCopyOption.ATOMIC_MOVE);
                } finally {
                    Files.deleteIfExists(staging);
                }
            }
        }
    }

    private boolean atCapacity() throws IOException {
        try (var entries = Files.list(directory)) {
            return entries.filter(path -> path.getFileName().toString().endsWith(".result"))
                    .limit(maximumRecords).count() >= maximumRecords;
        }
    }

    private void removeAbandonedStaging() throws IOException {
        try (var entries = Files.newDirectoryStream(directory, ".result-*.pending")) {
            for (Path path : entries) {
                if (path.getFileName().toString().matches("[.]result-[0-9]+[.]pending")
                        && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    Files.deleteIfExists(path);
                }
            }
        }
    }

    Optional<Completed> findSlot(DurableTaskIdentity identity) throws IOException {
        Path file = path(identity);
        try {
            if (!Files.readAttributes(file, java.nio.file.attribute.BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS)
                    .isRegularFile()) {
                throw new IOException("Durable result must be a regular file.");
            }
            try (var input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS)) {
                Completed result = decode(input.readNBytes(RECORD_BYTES + 1));
                if (!result.identity().executionId().equals(identity.executionId())
                        || result.identity().slot() != identity.slot()) {
                    throw new IOException("Durable result identity does not match its slot.");
                }
                return Optional.of(result);
            }
        } catch (NoSuchFileException missing) {
            return Optional.empty();
        }
    }

    synchronized Resolution resolve(DurableTaskIdentity identity, DistributedBatch.Task task, Simulation simulation)
            throws IOException {
        if (!identity.matches(task)) {
            throw new IllegalArgumentException("Durable identity does not match the task workload.");
        }
        var existing = findSlot(identity);
        if (existing.isPresent()) {
            if (!existing.get().identity().equals(identity)) {
                throw new SlotConflict();
            }
            return new Resolution(existing.get().compromised(), true);
        }
        if (atCapacity()) {
            throw new CapacityReached();
        }
        int compromised = simulation.run();
        save(new Completed(identity, task, compromised));
        return new Resolution(compromised, false);
    }

    static byte[] encode(Completed result) {
        var identity = result.identity();
        var task = result.task();
        var buffer = ByteBuffer.allocate(RECORD_BYTES);
        buffer.putInt(MAGIC).putLong(identity.executionId().getMostSignificantBits())
                .putLong(identity.executionId().getLeastSignificantBits()).putInt(identity.slot())
                .putInt(task.computers()).putInt(task.steps()).putInt(task.scenario()).putInt(result.compromised());
        buffer.put(digest(buffer.array()));
        return buffer.array();
    }

    static Completed decode(byte[] bytes) throws IOException {
        if (bytes.length != RECORD_BYTES || !MessageDigest.isEqual(digest(bytes),
                Arrays.copyOfRange(bytes, DATA_BYTES, RECORD_BYTES))) {
            throw new IOException("Durable result length or checksum does not match.");
        }
        var buffer = ByteBuffer.wrap(bytes);
        if (buffer.getInt() != MAGIC) {
            throw new IOException("Unsupported durable result format.");
        }
        try {
            var execution = new UUID(buffer.getLong(), buffer.getLong());
            int slot = buffer.getInt();
            var task = new DistributedBatch.Task(buffer.getInt(), buffer.getInt(), buffer.getInt());
            return new Completed(DurableTaskIdentity.forTask(execution, slot, task), task, buffer.getInt());
        } catch (IllegalArgumentException invalid) {
            throw new IOException("Invalid durable result fields.", invalid);
        }
    }

    private static byte[] digest(byte[] bytes) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update(bytes, 0, DATA_BYTES);
            return digest.digest();
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException("SHA-256 is required by the Java platform.", failure);
        }
    }
}
