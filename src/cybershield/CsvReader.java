package cybershield;

import java.io.IOException;
import java.io.PushbackReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/** Reads UTF-8 CSV with optional BOM, escaped quotes and embedded line breaks. */
final class CsvReader {
    private enum State { FIELD_START, UNQUOTED, QUOTED, AFTER_QUOTE }

    private CsvReader() {}

    static List<List<String>> read(Path path) throws IOException {
        try (var input = new PushbackReader(Files.newBufferedReader(path, StandardCharsets.UTF_8))) {
            int first = input.read();
            if (first != -1 && first != '\ufeff') {
                input.unread(first);
            }
            return readRows(input);
        }
    }

    private static List<List<String>> readRows(PushbackReader input) throws IOException {
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        State state = State.FIELD_START;
        int next;
        while ((next = input.read()) != -1) {
            char character = (char) next;
            if (state == State.QUOTED) {
                if (character == '"') {
                    state = State.AFTER_QUOTE;
                } else {
                    field.append(character);
                }
            } else if (character == '"') {
                if (state == State.UNQUOTED) {
                    throw malformed(rows, "quote within an unquoted field");
                }
                if (state == State.AFTER_QUOTE) {
                    field.append('"');
                }
                state = State.QUOTED;
            } else if (character == ',' || character == '\r' || character == '\n') {
                row.add(field.toString());
                field.setLength(0);
                state = State.FIELD_START;
                if (character != ',') {
                    rows.add(List.copyOf(row));
                    row.clear();
                    if (character == '\r') {
                        int following = input.read();
                        if (following != -1 && following != '\n') {
                            input.unread(following);
                        }
                    }
                }
            } else {
                if (state == State.AFTER_QUOTE) {
                    throw malformed(rows, "unexpected text after a closing quote");
                }
                field.append(character);
                state = State.UNQUOTED;
            }
        }
        if (state == State.QUOTED) {
            throw malformed(rows, "unterminated quoted field");
        }
        if (!row.isEmpty() || state != State.FIELD_START) {
            row.add(field.toString());
            rows.add(List.copyOf(row));
        }
        return List.copyOf(rows);
    }

    private static IOException malformed(List<List<String>> rows, String reason) {
        return new IOException("Malformed CSV record " + (rows.size() + 1) + ". " + reason + ".");
    }
}
