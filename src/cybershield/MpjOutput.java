package cybershield;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.List;
import java.util.function.Consumer;

/** Collects a bounded recent window of MPJ launcher output. */
final class MpjOutput {
    private record Line(String text, int bytes) {
    }

    private final MpjOutputLimits limits;
    private final ArrayDeque<Line> recent = new ArrayDeque<>();
    private int retainedBytes;

    private MpjOutput(MpjOutputLimits limits) {
        this.limits = limits;
    }

    static List<String> collect(InputStream input, MpjOutputLimits limits, Consumer<String> observer) throws IOException {
        var output = new MpjOutput(limits);
        byte[] line = new byte[limits.maxLineBytes()];
        int length = 0;
        boolean truncated = false;
        try (var reader = new BufferedInputStream(input)) {
            for (int value; (value = reader.read()) != -1;) {
                if (value == '\n') {
                    output.add(line, length, truncated, observer);
                    length = 0;
                    truncated = false;
                } else if (length < line.length) {
                    line[length++] = (byte) value;
                } else {
                    truncated = true;
                }
            }
        }
        if (length != 0 || truncated) {
            output.add(line, length, truncated, observer);
        }
        return output.recent.stream().map(Line::text).toList();
    }

    private void add(byte[] line, int length, boolean truncated, Consumer<String> observer) {
        int bytes = length > 0 && !truncated && line[length - 1] == '\r' ? length - 1 : length;
        String text = new String(line, 0, bytes, StandardCharsets.UTF_8);
        if (limits.maxLines() > 0 && bytes <= limits.maxBytes()) {
            while (recent.size() >= limits.maxLines() || retainedBytes + bytes > limits.maxBytes()) {
                retainedBytes -= recent.removeFirst().bytes();
            }
            recent.addLast(new Line(text, bytes));
            retainedBytes += bytes;
        }
        observer.accept(text);
    }
}
