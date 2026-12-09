package cybershield;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

/** Stages a complete checkpoint before making it visible to the restart path. */
final class CheckpointPublisher {
    @FunctionalInterface
    interface Writer {
        void write(FileChannel file, ByteBuffer contents) throws IOException;
    }

    private CheckpointPublisher() {
    }

    static void publish(Path checkpoint, ByteBuffer contents, boolean replace) throws IOException {
        publish(checkpoint, contents, replace, (file, data) -> {
            while (data.hasRemaining()) {
                file.write(data);
            }
        });
    }

    static void publish(Path checkpoint, ByteBuffer contents, boolean replace, Writer writer) throws IOException {
        int expectedBytes = contents.remaining();
        Path temporary = Files.createTempFile(checkpoint.getParent(), "tasks-", ".tmp");
        try {
            try (var out = FileChannel.open(temporary, StandardOpenOption.WRITE)) {
                writer.write(out, contents);
                if (out.size() != expectedBytes) {
                    throw new IOException("Incomplete checkpoint staging file.");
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
}
