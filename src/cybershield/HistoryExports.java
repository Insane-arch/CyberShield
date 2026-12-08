package cybershield;

import java.io.IOException;
import java.io.Writer;

final class HistoryExports {
    private HistoryExports() {}

    static void simulationCsv(Writer writer, HistoryRecord record) throws IOException {
        requireKind(record, HistoryRecord.Kind.SIMULATION);
        HistoryArchive.row(writer, "run_id", "completed_at_utc", "workspace", "execution", "scenario", "step",
                "computers", "newly_compromised", "total_compromised", "healthy", "verification");
        for (var row : record.simulation().rows()) {
            HistoryArchive.row(writer, record.id(), record.completedAt(), csvText(record.workspace()), csvText(record.execution()),
                    csvText(row.scenario()), row.step(), row.computers(), row.newlyCompromised(), row.compromised(),
                    row.computers() - row.compromised(), csvText(row.verification()));
        }
    }

    private static void requireKind(HistoryRecord record, HistoryRecord.Kind expected) {
        if (record.kind() != expected) {
            throw new IllegalArgumentException("Select a " + expected.name().toLowerCase(java.util.Locale.ROOT) + " run for this export.");
        }
    }

    private static String csvText(String value) {
        String stripped = value.stripLeading();
        return !stripped.isEmpty() && "=+-@".indexOf(stripped.charAt(0)) >= 0 ? "'" + value : value;
    }
}
