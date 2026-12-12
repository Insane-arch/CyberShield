package cybershield;

import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Stages trace rows beside their final destination until writing succeeds. */
final class TraceCsv {
    @FunctionalInterface
    interface Rows {
        void writeTo(BufferedWriter writer) throws IOException;
    }

    private TraceCsv() {
    }

    static Path publish(Path destination, Rows rows) throws IOException {
        Path target = destination.toAbsolutePath().normalize();
        if (target.getFileName() == null) {
            throw new IllegalArgumentException("The trace destination must name a file.");
        }
        Path temporary = Files.createTempFile(target.getParent(), ".cybershield-trace-", ".csv");
        try {
            try (var writer = Files.newBufferedWriter(temporary)) {
                rows.writeTo(writer);
            }
            Files.move(temporary, target);
            return destination;
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
}
