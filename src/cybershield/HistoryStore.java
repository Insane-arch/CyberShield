package cybershield;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

final class HistoryStore {
    private static final long MAX_ARCHIVE_BYTES = 32L * 1024 * 1024;
    private static final String EXTENSION = ".run.csv";

    record Load(List<HistoryRecord> records, List<String> problems) {
        Load {
            records = List.copyOf(records);
            problems = List.copyOf(problems);
        }
    }

    private final Path directory;

    HistoryStore(Path directory) {
        this.directory = directory.toAbsolutePath().normalize();
    }

    static HistoryStore forUser() {
        String local = System.getenv("LOCALAPPDATA");
        Path root = local == null || local.isBlank()
                ? Path.of(System.getProperty("user.home"), ".cybershield") : Path.of(local, "CyberShield");
        return new HistoryStore(root.resolve("history"));
    }

    Path directory() {
        return directory;
    }

    synchronized void save(HistoryRecord record) throws IOException {
        Files.createDirectories(directory);
        Path target = file(record.id());
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new java.nio.file.FileAlreadyExistsException(target.toString());
        }
        Path temporary = Files.createTempFile(directory, ".history-", ".tmp");
        try {
            HistoryArchive.write(temporary, record);
            checkSize(temporary);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException unavailable) {
                Files.move(temporary, target);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    Load load() throws IOException {
        if (Files.notExists(directory)) {
            return new Load(List.of(), List.of());
        }
        var records = new ArrayList<HistoryRecord>();
        var problems = new ArrayList<String>();
        try (var files = Files.list(directory)) {
            for (Path path : files.filter(candidate -> candidate.getFileName().toString().endsWith(EXTENSION))
                    .filter(candidate -> Files.isRegularFile(candidate, LinkOption.NOFOLLOW_LINKS)).sorted().toList()) {
                try {
                    checkSize(path);
                    HistoryRecord entry = HistoryArchive.read(path);
                    if (!path.equals(file(entry.id()))) {
                        throw new IOException("The recorded ID differs from the filename.");
                    }
                    records.add(entry);
                } catch (IOException failure) {
                    problems.add(path.getFileName() + " • " + failure.getMessage());
                }
            }
        }
        records.sort(Comparator.comparing(HistoryRecord::completedAt).reversed().thenComparing(HistoryRecord::id));
        return new Load(records, problems);
    }

    synchronized boolean delete(UUID id) throws IOException {
        return Files.deleteIfExists(file(id));
    }

    private Path file(UUID id) {
        return directory.resolve(id.toString() + EXTENSION);
    }

    private static void checkSize(Path path) throws IOException {
        if (Files.size(path) > MAX_ARCHIVE_BYTES) {
            throw new IOException("History archive exceeds 32 MiB.");
        }
    }
}
