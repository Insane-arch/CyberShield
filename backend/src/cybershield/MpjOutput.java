package cybershield;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.CharBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Consumer;

/** Collects a bounded recent window of MPJ launcher output. */
final class MpjOutput {
    private static final int MAX_REQUIRED_RECORDS = 256;

    private record Line(long sequence, String text, int bytes) {
    }

    record Capture(List<String> lines, MpjOutputStats stats) {
    }

    private final MpjOutputLimits limits;
    private final ArrayDeque<Line> recent = new ArrayDeque<>();
    private final List<Line> required = new ArrayList<>();
    private Line lastCheckpoint;
    private Line rankFailure;
    private int retainedBytes;
    private long sequence;
    private long droppedLines;
    private long droppedBytes;
    private long truncatedLines;

    private MpjOutput(MpjOutputLimits limits) {
        this.limits = limits;
    }

    static Capture collect(InputStream input, MpjOutputLimits limits, Consumer<String> observer) throws IOException {
        var output = new MpjOutput(limits);
        byte[] line = new byte[limits.maxLineBytes()];
        int length = 0;
        long rawBytes = 0;
        boolean previousWasCarriageReturn = false;
        try (var reader = new BufferedInputStream(input)) {
            for (int value; (value = reader.read()) != -1;) {
                if (value == '\n' && previousWasCarriageReturn) {
                    previousWasCarriageReturn = false;
                    continue;
                }
                previousWasCarriageReturn = value == '\r';
                if (value == '\n' || previousWasCarriageReturn) {
                    output.add(line, length, rawBytes, observer);
                    length = 0;
                    rawBytes = 0;
                } else {
                    rawBytes++;
                    if (length < line.length) {
                        line[length++] = (byte) value;
                    }
                }
            }
        }
        if (rawBytes != 0) {
            output.add(line, length, rawBytes, observer);
        }
        var combined = new ArrayList<>(output.required);
        combined.addAll(output.recent);
        if (output.lastCheckpoint != null) {
            combined.add(output.lastCheckpoint);
        }
        if (output.rankFailure != null) {
            combined.add(output.rankFailure);
        }
        combined.sort(Comparator.comparingLong(Line::sequence));
        return new Capture(combined.stream().map(Line::text).toList(),
                new MpjOutputStats(output.droppedLines, output.droppedBytes, output.truncatedLines));
    }

    private void add(byte[] line, int length, long rawBytes, Consumer<String> observer) throws IOException {
        int bytes = (int) Math.min(length, rawBytes);
        boolean truncated = rawBytes > bytes;
        String text;
        if (truncated) {
            // A byte limit can split the final character of an otherwise valid prefix.
            var decoder = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPLACE);
            var input = ByteBuffer.wrap(line, 0, bytes);
            var decoded = CharBuffer.allocate(bytes);
            decoder.decode(input, decoded, false);
            text = decoded.flip().toString();
            bytes = input.position();
            truncatedLines++;
            droppedBytes += rawBytes - bytes;
        } else {
            text = new String(line, 0, bytes, StandardCharsets.UTF_8);
        }
        var entry = new Line(sequence++, text, bytes);
        if (MpjBatchResult.requiredOutput(text) || MpjGraphResult.requiredOutput(text)) {
            if (truncated || required.size() == MAX_REQUIRED_RECORDS) {
                throw new IOException("MPJ exceeded the limit for required result records.");
            }
            required.add(entry);
        } else if (text.startsWith(MpjGraphResult.CHECKPOINT_SAVED_PREFIX)) {
            if (lastCheckpoint != null) {
                discard(lastCheckpoint);
            }
            lastCheckpoint = entry;
        } else if (MpjProcess.rankFailureLine(text)) {
            if (rankFailure == null) {
                rankFailure = entry;
            } else {
                discard(entry);
            }
        } else if (limits.maxLines() > 0 && bytes <= limits.maxBytes()) {
            while (recent.size() >= limits.maxLines() || retainedBytes + bytes > limits.maxBytes()) {
                Line oldest = recent.removeFirst();
                retainedBytes -= oldest.bytes();
                discard(oldest);
            }
            recent.addLast(entry);
            retainedBytes += bytes;
        } else {
            discard(entry);
        }
        observer.accept(text);
    }

    private void discard(Line entry) {
        droppedLines++;
        droppedBytes += entry.bytes();
    }
}
