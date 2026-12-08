package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Set;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

final class RunHistoryPanel extends JPanel {
    private static final String ALL_WORKSPACES = "All workspaces";
    private final JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEADING));
    private final JComboBox<String> workspace = new JComboBox<>(new String[]{ALL_WORKSPACES});
    private List<HistoryRecord> records = List.of();
    private final HistoryTable simulations = new HistoryTable("Simulation history", Set.of(HistoryRecord.Kind.SIMULATION));
    private final HistoryTable benchmarks = new HistoryTable("Benchmark and comparison history",
            Set.of(HistoryRecord.Kind.BENCHMARK, HistoryRecord.Kind.COMPARISON));
    private final JTabbedPane views = new JTabbedPane();

    RunHistoryPanel() {
        super(new BorderLayout(8, 8));
        JLabel workspaceLabel = new JLabel("Workspace");
        workspaceLabel.setLabelFor(workspace);
        workspace.getAccessibleContext().setAccessibleName("Filter by workspace");
        filters.add(workspaceLabel);
        filters.add(workspace);
        add(filters, BorderLayout.NORTH);
        workspace.addActionListener(event -> applyFilters());
        views.addTab("Simulations", simulations);
        views.addTab("Benchmarks and comparisons", benchmarks);
        add(views, BorderLayout.CENTER);
    }

    void display(List<HistoryRecord> records) {
        this.records = List.copyOf(records);
        String selection = (String) workspace.getSelectedItem();
        var choices = new java.util.ArrayList<String>();
        choices.add(ALL_WORKSPACES);
        choices.addAll(records.stream().map(HistoryRecord::workspace).distinct().sorted().toList());
        workspace.setModel(new javax.swing.DefaultComboBoxModel<>(choices.toArray(String[]::new)));
        workspace.setSelectedItem(choices.contains(selection) ? selection : ALL_WORKSPACES);
        applyFilters();
    }

    private void applyFilters() {
        String choice = (String) workspace.getSelectedItem();
        var matching = records.stream().filter(record -> ALL_WORKSPACES.equals(choice) || record.workspace().equals(choice)).toList();
        simulations.show(matching);
        benchmarks.show(matching);
    }
}
