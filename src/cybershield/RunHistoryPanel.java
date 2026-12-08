package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Set;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

final class RunHistoryPanel extends JPanel {
    private static final String ALL_WORKSPACES = "All workspaces";
    private final JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEADING));
    private final JTextField search = new JTextField(24);
    private final JComboBox<String> workspace = new JComboBox<>(new String[]{ALL_WORKSPACES});
    private List<HistoryRecord> records = List.of();
    private final HistoryTable simulations = new HistoryTable("Simulation history", Set.of(HistoryRecord.Kind.SIMULATION));
    private final HistoryTable benchmarks = new HistoryTable("Benchmark and comparison history",
            Set.of(HistoryRecord.Kind.BENCHMARK, HistoryRecord.Kind.COMPARISON));
    private final HistoryDetailsPanel details = new HistoryDetailsPanel();
    private final JTabbedPane views = new JTabbedPane();

    RunHistoryPanel() {
        super(new BorderLayout(8, 8));
        JLabel workspaceLabel = new JLabel("Workspace");
        workspaceLabel.setLabelFor(workspace);
        workspace.getAccessibleContext().setAccessibleName("Filter by workspace");
        filters.add(workspaceLabel);
        filters.add(workspace);
        JLabel searchLabel = new JLabel("Search runs");
        searchLabel.setLabelFor(search);
        search.getAccessibleContext().setAccessibleName(searchLabel.getText());
        filters.add(searchLabel);
        filters.add(search);
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { applyFilters(); }
            @Override public void removeUpdate(DocumentEvent event) { applyFilters(); }
            @Override public void changedUpdate(DocumentEvent event) { applyFilters(); }
        });
        add(filters, BorderLayout.NORTH);
        workspace.addActionListener(event -> applyFilters());
        views.addTab("Simulations", simulations);
        views.addTab("Benchmarks and comparisons", benchmarks);
        var content = new JSplitPane(JSplitPane.VERTICAL_SPLIT, views, details);
        content.setResizeWeight(0.55);
        add(content, BorderLayout.CENTER);
        views.addChangeListener(event -> updateDetails());
        simulations.onSelection(this::updateDetails);
        benchmarks.onSelection(this::updateDetails);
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
        String query = search.getText().strip().toLowerCase(java.util.Locale.ROOT);
        var matching = records.stream()
                .filter(record -> ALL_WORKSPACES.equals(choice) || record.workspace().equals(choice))
                .filter(record -> matches(record, query)).toList();
        simulations.show(matching);
        benchmarks.show(matching);
    }

    HistoryRecord selected() {
        return views.getSelectedComponent() == simulations ? simulations.selected() : benchmarks.selected();
    }

    private void updateDetails() {
        details.display(selected());
    }

    private static boolean matches(HistoryRecord record, String query) {
        return query.isEmpty() || java.util.stream.Stream.of(record.kind().name(), record.workspace(), record.execution(),
                        record.id().toString(), record.completedAt().toString(), record.settings().toString())
                .anyMatch(value -> value.toLowerCase(java.util.Locale.ROOT).contains(query));
    }
}
