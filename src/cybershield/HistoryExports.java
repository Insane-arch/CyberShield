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

    static void benchmarkCsv(Writer writer, HistoryRecord record) throws IOException {
        requireKind(record, HistoryRecord.Kind.BENCHMARK);
        HistoryArchive.row(writer, "run_id", "completed_at_utc", "workspace", "execution", "mode", "timing_scope",
                "scenario", "trial", "elapsed_ns", "parallelism", "speedup", "efficiency", "verification");
        for (var row : record.benchmark().rows()) {
            HistoryArchive.row(writer, record.id(), record.completedAt(), csvText(record.workspace()), csvText(record.execution()),
                    csvText(row.mode()), csvText(row.scope()), csvText(row.scenario()), row.trial(), row.elapsedNanos(),
                    row.parallelism(), row.speedup(), row.efficiency(), csvText(row.verification()));
        }
    }

    static void comparisonCsv(Writer writer, HistoryRecord record) throws IOException {
        requireKind(record, HistoryRecord.Kind.COMPARISON);
        HistoryArchive.row(writer, "run_id", "completed_at_utc", "topology", "computers", "steps", "repetitions", "tasks",
                "mode", "timing_scope", "elapsed_ns", "parallelism", "speedup", "efficiency", "verification");
        var settings = record.settings();
        for (var row : record.benchmark().rows()) {
            HistoryArchive.row(writer, record.id(), record.completedAt(), csvText(settings.getOrDefault("Topology", "")),
                    csvText(settings.getOrDefault("Computers", "")), csvText(settings.getOrDefault("Steps", "")),
                    csvText(settings.getOrDefault("Repetitions", "")), csvText(settings.getOrDefault("Tasks", "")),
                    csvText(row.mode()), csvText(row.scope()), row.elapsedNanos(), row.parallelism(), row.speedup(),
                    row.efficiency(), csvText(row.verification()));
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
