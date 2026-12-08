package cybershield;

import java.io.IOException;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

final class HistoryArchive {
    private static final String VERSION = "1";

    private HistoryArchive() {}

    static void write(Path path, HistoryRecord record) throws IOException {
        try (var writer = Files.newBufferedWriter(path)) {
            row(writer, "run", VERSION, record.id(), record.completedAt(), record.kind(), record.workspace(), record.execution());
            for (var setting : record.settings().entrySet()) {
                row(writer, "setting", setting.getKey(), setting.getValue());
            }
            if (record.simulation() != null) {
                for (var result : record.simulation().rows()) {
                    row(writer, "simulation", result.scenario(), result.step(), result.computers(), result.newlyCompromised(),
                            result.compromised(), result.verification());
                }
            } else {
                for (var result : record.benchmark().rows()) {
                    row(writer, "benchmark", result.mode(), result.scope(), result.scenario(), result.trial(), result.elapsedNanos(),
                            result.parallelism(), result.speedup(), result.efficiency(), result.verification());
                }
            }
        }
    }

    static HistoryRecord read(Path path) throws IOException {
        var rows = CsvReader.read(path);
        if (rows.isEmpty()) {
            throw new IOException("Missing history header.");
        }
        var header = rows.getFirst();
        if (header.size() != 7 || !header.getFirst().equals("run") || !header.get(1).equals(VERSION)) {
            throw new IOException("Unsupported history archive format.");
        }
        try {
            UUID id = UUID.fromString(header.get(2));
            var timestamp = Instant.parse(header.get(3));
            var kind = HistoryRecord.Kind.valueOf(header.get(4));
            var settings = new LinkedHashMap<String, String>();
            var simulation = new ArrayList<RecordedSimulation.Row>();
            var benchmark = new ArrayList<RecordedBenchmark.Row>();
            for (var record : rows.subList(1, rows.size())) {
                switch (record.getFirst()) {
                    case "setting" -> {
                        expectSize(record, 3);
                        if (settings.putIfAbsent(record.get(1), record.get(2)) != null) {
                            throw new IOException("Duplicate history setting.");
                        }
                    }
                    case "simulation" -> {
                        expectSize(record, 7);
                        simulation.add(new RecordedSimulation.Row(record.get(1), optional(record.get(2), Integer::valueOf),
                                Integer.parseInt(record.get(3)), optional(record.get(4), Integer::valueOf),
                                Integer.parseInt(record.get(5)), record.get(6)));
                    }
                    case "benchmark" -> {
                        expectSize(record, 10);
                        benchmark.add(new RecordedBenchmark.Row(record.get(1), record.get(2), record.get(3),
                                optional(record.get(4), Integer::valueOf), optional(record.get(5), Long::valueOf),
                                optional(record.get(6), Integer::valueOf), optional(record.get(7), Double::valueOf),
                                optional(record.get(8), Double::valueOf), record.get(9)));
                    }
                    default -> throw new IOException("Unrecognized history record type.");
                }
            }
            boolean isSimulation = kind == HistoryRecord.Kind.SIMULATION;
            if (isSimulation && !benchmark.isEmpty() || !isSimulation && !simulation.isEmpty()) {
                throw new IOException("History results do not match their recorded kind.");
            }
            return new HistoryRecord(id, timestamp, header.get(5), header.get(6), settings,
                    isSimulation ? new RecordedSimulation(simulation) : null,
                    isSimulation ? null : new RecordedBenchmark(kind == HistoryRecord.Kind.COMPARISON, benchmark));
        } catch (IllegalArgumentException | java.time.DateTimeException failure) {
            throw new IOException("Invalid history value. " + failure.getMessage(), failure);
        }
    }

    private static <T> T optional(String value, java.util.function.Function<String, T> parse) {
        return value.isEmpty() ? null : parse.apply(value);
    }

    private static void expectSize(List<String> record, int size) throws IOException {
        if (record.size() != size) {
            throw new IOException("Unexpected history field count.");
        }
    }

    static void row(Writer output, Object... fields) throws IOException {
        for (int index = 0; index < fields.length; index++) {
            if (index > 0) {
                output.write(',');
            }
            String field = fields[index] == null ? "" : fields[index].toString();
            if (field.indexOf(',') >= 0 || field.indexOf('"') >= 0 || field.indexOf('\n') >= 0 || field.indexOf('\r') >= 0) {
                output.write('"');
                output.write(field.replace("\"", "\"\""));
                output.write('"');
            } else {
                output.write(field);
            }
        }
        output.write(System.lineSeparator());
    }
}
