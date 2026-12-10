package cybershield;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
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

    @FunctionalInterface
    interface Replacement {
        void move(Path temporary, Path checkpoint) throws IOException;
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
        publish(checkpoint, contents, replace, writer, (temporary, target) ->
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING));
    }

    static void publish(Path checkpoint, ByteBuffer contents, boolean replace, Writer writer, Replacement replacement)
            throws IOException {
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
                try {
                    replacement.move(temporary, checkpoint);
                } catch (AtomicMoveNotSupportedException failure) {
                    throw new IOException("The checkpoint filesystem must support atomic replacement.", failure);
                }
            } else {
                Files.move(temporary, checkpoint);
            }
        } catch (IOException | RuntimeException | Error failure) {
            try {
                Files.deleteIfExists(temporary);
            } catch (IOException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }
}
