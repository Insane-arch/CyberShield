package cybershield;

import java.awt.BorderLayout;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.table.DefaultTableModel;

final class HistoryDetailsPanel extends JPanel {
    private final JTextArea settings = new JTextArea(5, 55);
    private final JTable results = new JTable();

    HistoryDetailsPanel() {
        super(new BorderLayout());
        settings.setEditable(false);
        settings.getAccessibleContext().setAccessibleName("Saved run settings");
        results.getAccessibleContext().setAccessibleName("Saved run result rows");
        var views = new JTabbedPane();
        views.addTab("Result rows", new JScrollPane(results));
        views.addTab("Saved settings", new JScrollPane(settings));
        add(views, BorderLayout.CENTER);
        display(null);
    }

    void display(HistoryRecord record) {
        if (record == null) {
            settings.setText("Select a saved run to inspect its settings.");
            results.setModel(new DefaultTableModel());
            return;
        }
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
        var rows = new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
        };
        if (simulation) {
            for (var result : record.simulation().rows()) {
                rows.addRow(new Object[]{result.scenario(), result.step(), result.computers(), result.newlyCompromised(),
                        result.compromised(), result.verification()});
            }
        } else {
            for (var result : record.benchmark().rows()) {
                rows.addRow(new Object[]{result.mode(), result.scope(), result.scenario(), result.trial(), result.elapsedNanos(),
                        result.parallelism(), result.speedup(), result.efficiency(), result.verification()});
            }
        }
        results.setModel(rows);
    }
}
