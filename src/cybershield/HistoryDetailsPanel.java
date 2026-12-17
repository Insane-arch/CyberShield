package cybershield;

import java.awt.BorderLayout;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.DefaultTableModel;

final class HistoryDetailsPanel extends JPanel {
    private final JLabel summary = new JLabel();
    private final JTextArea settings = new JTextArea(5, 55);
    private final JPanel trend = new JPanel(new java.awt.GridLayout(0, 1, 0, 6));
    private HistoryRecord current;
    private java.util.List<HistoryRecord> archive = java.util.List.of();
    private final JTable results = new JTable();

    HistoryDetailsPanel() {
        super(new BorderLayout());
        summary.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        summary.setFont(summary.getFont().deriveFont(java.awt.Font.BOLD));
        summary.putClientProperty("html.disable", true);
        summary.getAccessibleContext().setAccessibleName("Selected run summary");
        add(summary, BorderLayout.NORTH);
        settings.setEditable(false);
        settings.getAccessibleContext().setAccessibleName("Saved run settings");
        results.getAccessibleContext().setAccessibleName("Saved run result rows");
        var views = new JTabbedPane();
        views.addTab("Result rows", new JScrollPane(results));
        views.addTab("Saved settings", new JScrollPane(settings));
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        aligned.add(trend, BorderLayout.NORTH);
        views.addTab("Timing trend", new JScrollPane(aligned));
        results.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        views.addChangeListener(event -> {
            if (views.getSelectedIndex() == 2) showTrend();
        });
        add(views, BorderLayout.CENTER);
        display(null, java.util.List.of());
    }

    private void showTrend() {
        trend.removeAll();
        int index = results.getSelectedRow();
        if (index < 0 || current == null || current.benchmark() == null) {
            trend.add(new JLabel("Select a benchmark row under Result rows to compare matching runs."));
        } else {
            var target = current.benchmark().rows().get(results.convertRowIndexToModel(index));
            var samples = new java.util.LinkedHashMap<HistoryRecord, Long>();
            for (var run : archive) {
                if (run.kind() != current.kind() || !run.workspace().equals(current.workspace())
                        || !run.execution().equals(current.execution()) || !run.settings().equals(current.settings())) continue;
                for (var row : run.benchmark().rows()) {
                    if (sameSeries(target, row)) {
                        samples.put(run, row.elapsedNanos());
                        break;
                    }
                }
                if (samples.size() == 10) break;
            }
            trend.add(new JLabel(target.mode() + " · " + target.scope() + " · newest first"));
            if (samples.size() < 2) {
                trend.add(new JLabel("Two verified runs with matching settings and timing scope are required."));
            } else {
                long max = java.util.Collections.max(samples.values());
                var format = java.time.format.DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss")
                        .withZone(java.time.ZoneId.systemDefault());
                samples.forEach((run, nanos) -> {
                    String date = format.format(run.completedAt());
                    JPanel line = new JPanel(new BorderLayout(12, 0));
                    line.add(new JLabel(date), BorderLayout.WEST);
                    line.add(new MetricBar(date, String.format(java.util.Locale.ROOT, "%.6f ms", nanos / 1e6),
                            nanos, max, DesktopAppearance.PRIMARY), BorderLayout.CENTER);
                    trend.add(line);
                });
            }
        }
        trend.revalidate();
        trend.repaint();
    }

    static boolean sameSeries(RecordedBenchmark.Row target, RecordedBenchmark.Row row) {
        return target.elapsedNanos() != null && row.elapsedNanos() != null && row.mode().equals(target.mode()) && row.scope().equals(target.scope())
                && row.scenario().equals(target.scenario()) && java.util.Objects.equals(row.trial(), target.trial())
                && java.util.Objects.equals(row.parallelism(), target.parallelism())
                && switch (row.verification()) {
                    case "Verified", "Final states verified", "Engine states and reference counts verified",
                            "Reference counts verified" -> true;
                    default -> false;
                };
    }

    void display(HistoryRecord record, java.util.List<HistoryRecord> records) {
        current = record;
        archive = records;
        trend.removeAll();
        trend.add(new JLabel("Select a benchmark row under Result rows to compare matching runs."));
        if (record == null) {
            summary.setText("Select a saved run");
            summary.setToolTipText(null);
            settings.setText("Select a saved run to inspect its settings.");
            results.setModel(new DefaultTableModel());
            return;
        }
        summary.setText(record.workspace() + " · " + record.execution() + " · " + record.resultRows() + " result rows");
        summary.setToolTipText("Completed " + record.completedAt());
        StringBuilder text = new StringBuilder();
        text.append(record.workspace()).append(" · ").append(record.execution()).append('\n')
                .append("Run ID ").append(record.id()).append('\n')
                .append("Completed ").append(record.completedAt()).append("\n\n");
        record.settings().forEach((key, value) -> text.append(key).append(" = ").append(value).append('\n'));
        settings.setText(text.toString());
        settings.setCaretPosition(0);

        boolean simulation = record.simulation() != null;
        String[] columns = simulation
                ? new String[]{"Scenario", "Step", "Computers", "Newly compromised", "Compromised", "Verification"}
                : new String[]{"Mode", "Scope", "Scenario", "Trial", "Elapsed (ns)", "Parallelism", "Speedup", "Efficiency", "Verification"};
        results.setModel(new javax.swing.table.AbstractTableModel() {
            @Override public int getColumnCount() { return columns.length; }
            @Override public int getRowCount() { return record.resultRows(); }
            @Override public String getColumnName(int column) { return columns[column]; }

            @Override public Object getValueAt(int index, int column) {
                if (simulation) {
                    var row = record.simulation().rows().get(index);
                    return switch (column) {
                        case 0 -> row.scenario();
                        case 1 -> row.step();
                        case 2 -> row.computers();
                        case 3 -> row.newlyCompromised();
                        case 4 -> row.compromised();
                        case 5 -> row.verification();
                        default -> throw new IndexOutOfBoundsException(column);
                    };
                }
                var row = record.benchmark().rows().get(index);
                return switch (column) {
                    case 0 -> row.mode();
                    case 1 -> row.scope();
                    case 2 -> row.scenario();
                    case 3 -> row.trial();
                    case 4 -> row.elapsedNanos();
                    case 5 -> row.parallelism();
                    case 6 -> row.speedup();
                    case 7 -> row.efficiency();
                    case 8 -> row.verification();
                    default -> throw new IndexOutOfBoundsException(column);
                };
            }
        });
    }
}
