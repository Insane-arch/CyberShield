package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingWorker;
import javax.swing.JTabbedPane;
import javax.swing.JSplitPane;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

final class RunHistoryPanel extends JPanel {
    private static final String ALL_WORKSPACES = "All workspaces";
    private final HistoryStore store;
    private final JButton reload = new JButton("Reload history");
    private final JButton remove = new JButton("Delete selected run");
    private final JLabel status = new JLabel(" ");
    private boolean busy;
    private boolean refreshPending;
    private final JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEADING));
    private final JTextField search = new JTextField(24);
    private final JComboBox<String> workspace = new JComboBox<>(new String[]{ALL_WORKSPACES});
    private List<HistoryRecord> records = List.of();
    private final HistoryTable simulations = new HistoryTable("Simulation history", Set.of(HistoryRecord.Kind.SIMULATION));
    private final HistoryTable benchmarks = new HistoryTable("Benchmark and comparison history",
            Set.of(HistoryRecord.Kind.BENCHMARK, HistoryRecord.Kind.COMPARISON));
    private final HistoryDetailsPanel details = new HistoryDetailsPanel();
    private final JTabbedPane views = new JTabbedPane();

    RunHistoryPanel(HistoryStore store) {
        super(new BorderLayout(8, 8));
        this.store = store;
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
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
        actions.add(reload);
        actions.add(remove);
        actions.add(status);
        add(actions, BorderLayout.SOUTH);
        remove.setEnabled(false);
        reload.addActionListener(event -> requestReload());
        remove.addActionListener(event -> deleteSelected());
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
        updateActions();
    }

    private void updateActions() {
        reload.setEnabled(!busy);
        remove.setEnabled(!busy && selected() != null);
    }

    void requestReload() {
        if (busy) {
            refreshPending = true;
            return;
        }
        perform("Loading run history…", store::load, loaded -> {
            display(loaded.records());
            int unreadable = loaded.problems().size();
            status.setText(loaded.records().size() + " saved runs" + (unreadable == 0 ? "" : " · " + unreadable + " unreadable"));
            status.setToolTipText(unreadable == 0 ? store.directory().toString() : String.join(" | ", loaded.problems()));
        });
    }

    private void deleteSelected() {
        var entry = selected();
        if (entry == null) {
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this, "Delete the saved history for " + entry.execution() + "?",
                "Delete saved run", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.OK_OPTION) {
            perform("Deleting saved run…", () -> store.delete(entry.id()), ignored -> requestReload());
        }
    }

    private <T> void perform(String message, Callable<T> operation, Consumer<T> completion) {
        busy = true;
        status.setText(message);
        status.setToolTipText(null);
        updateActions();
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception {
                return operation.call();
            }

            @Override protected void done() {
                busy = false;
                try {
                    completion.accept(get());
                } catch (InterruptedException failure) {
                    status.setText("History operation interrupted.");
                } catch (ExecutionException failure) {
                    status.setText("History operation failed.");
                    status.setToolTipText(failure.getCause().getMessage());
                }
                updateActions();
                if (refreshPending && !busy) {
                    refreshPending = false;
                    requestReload();
                }
            }
        }.execute();
    }

    private static boolean matches(HistoryRecord record, String query) {
        return query.isEmpty() || java.util.stream.Stream.of(record.kind().name(), record.workspace(), record.execution(),
                        record.id().toString(), record.completedAt().toString(), record.settings().toString())
                .anyMatch(value -> value.toLowerCase(java.util.Locale.ROOT).contains(query));
    }
}
