package cybershield;

import java.io.IOException;
import java.io.Writer;
import java.util.List;
import java.util.Locale;

final class HistoryReports {
    private HistoryReports() {}

    static void plain(Writer output, HistoryRecord record) throws IOException {
        line(output, "CyberShield run report");
        line(output, "");
        for (var item : summary(record)) {
            line(output, item.getFirst() + "  " + item.getLast());
        }
        line(output, "");
        line(output, "Settings");
        for (var entry : record.settings().entrySet()) {
            line(output, entry.getKey() + "  " + entry.getValue());
        }
        line(output, "");
        line(output, "Results");
        line(output, String.join("  |  ", columns(record)));
        for (var row : rows(record)) {
            line(output, String.join("  |  ", row));
        }
    }

    private static List<List<String>> summary(HistoryRecord record) {
        return List.of(List.of("Run ID", record.id().toString()), List.of("Completed (UTC)", record.completedAt().toString()),
                List.of("Workspace", record.workspace()), List.of("Execution", record.execution()),
                List.of("Run type", record.kind().name()), List.of("Result rows", Integer.toString(record.resultRows())));
    }

    private static List<String> columns(HistoryRecord record) {
        return record.simulation() != null
                ? List.of("Scenario", "Step", "Computers", "Newly compromised", "Compromised", "Healthy", "Verification")
                : List.of("Mode", "Timing scope", "Scenario", "Trial", "Duration (ms)", "Parallelism", "Speedup", "Efficiency", "Verification");
    }

    private static List<List<String>> rows(HistoryRecord record) {
        if (record.simulation() != null) {
            return record.simulation().rows().stream().map(row -> List.of(row.scenario(), value(row.step()), value(row.computers()),
                    value(row.newlyCompromised()), value(row.compromised()), value(row.computers() - row.compromised()),
                    row.verification())).toList();
        }
        return record.benchmark().rows().stream().map(row -> List.of(row.mode(), row.scope(), row.scenario(), value(row.trial()),
                row.elapsedNanos() == null ? "" : String.format(Locale.ROOT, "%.6f", row.elapsedNanos() / 1_000_000.0),
                value(row.parallelism()), value(row.speedup()), row.efficiency() == null ? ""
                        : String.format(Locale.ROOT, "%.2f%%", row.efficiency() * 100), row.verification())).toList();
    }

    private static String value(Object field) {
        return field == null ? "" : field.toString();
    }

    private static void line(Writer output, String text) throws IOException {
        output.write(text);
        output.write(System.lineSeparator());
    }
}
