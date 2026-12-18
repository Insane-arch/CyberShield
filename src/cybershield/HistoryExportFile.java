package cybershield;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

final class HistoryExportFile {
    enum Format {
        CSV(".csv"), TEXT(".txt"), MARKDOWN(".md"), HTML(".html"), PDF(".pdf");

        final String extension;

        Format(String extension) {
            this.extension = extension;
        }
    }

    @FunctionalInterface
    interface Content {
        void write(Writer writer) throws IOException;
    }

    private HistoryExportFile() {}

    static Path write(Path requested, Format format, boolean replace, Content content) throws IOException {
        Path target = validate(requested, format);
        if (!replace && Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new java.nio.file.FileAlreadyExistsException(target.toString());
        }
        Path temporary = Files.createTempFile(target.getParent(), ".cybershield-export-", ".tmp");
        try {
            try (var writer = Files.newBufferedWriter(temporary)) {
                content.write(writer);
            }
            if (format == Format.PDF) PrintReport.convert(temporary);
            if (replace) {
                try {
                    Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException unavailable) {
                    Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
                }
            } else {
                Files.move(temporary, target);
            }
            return target;
        } catch (IOException failure) {
            throw new IOException("Could not write " + target.getFileName() + ". " + failure.getMessage(), failure);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    static Path validate(Path requested, Format format) throws IOException {
        Path target = requested.toAbsolutePath().normalize();
        Path name = target.getFileName();
        if (name == null || !name.toString().toLowerCase(Locale.ROOT).endsWith(format.extension)) {
            throw new IllegalArgumentException("Choose a filename ending in " + format.extension + ".");
        }
        if (!Files.isDirectory(target.getParent())) {
            throw new IOException("The destination folder does not exist.");
        }
        if (Files.exists(target, LinkOption.NOFOLLOW_LINKS) && !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("The destination must be a regular file.");
        }
        return target;
    }
}
