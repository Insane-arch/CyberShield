package cybershield;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Locale;

final class HistoryExportFile {
    enum Format {
        CSV(".csv"), TEXT(".txt"), MARKDOWN(".md");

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
