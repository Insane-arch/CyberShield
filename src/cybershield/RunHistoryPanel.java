package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.SwingUtilities;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
    private final JButton export = new JButton("Export CSV…");
    private final JButton report = new JButton("Save report…");
    private final JButton remove = new JButton("Delete selected run");
    private final JLabel status = new JLabel(" ");
    private boolean busy;
    private boolean refreshPending;
    private final JPanel filters = new JPanel(new FlowLayout(FlowLayout.LEADING));
    private final JTextField search = new JTextField(24);
    private final JComboBox<String> workspace = new JComboBox<>(new String[]{ALL_WORKSPACES});
    private final JComboBox<String> mode = new JComboBox<>();
    private final JComboBox<String> verification = new JComboBox<>();
    private final JComboBox<String> date = new JComboBox<>();
    private final JButton preview = new JButton("Preview");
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
        workspaceLabel.setDisplayedMnemonic(java.awt.event.KeyEvent.VK_W);
        workspace.getAccessibleContext().setAccessibleName("Filter by workspace");
        filters.add(workspaceLabel);
        filters.add(workspace);
        JLabel searchLabel = new JLabel("Search runs");
        searchLabel.setLabelFor(search);
        searchLabel.setDisplayedMnemonic(java.awt.event.KeyEvent.VK_S);
        search.getAccessibleContext().setAccessibleName(searchLabel.getText());
        filters.add(searchLabel);
        filters.add(search);
        JButton clearFilters = new JButton("Clear filters");
        clearFilters.addActionListener(event -> {
            workspace.setSelectedItem(ALL_WORKSPACES);
            mode.setSelectedIndex(0);
            verification.setSelectedIndex(0);
            date.setSelectedIndex(0);
            search.setText("");
        });
        filters.add(clearFilters);
        filters.setBorder(javax.swing.BorderFactory.createTitledBorder("Filter saved runs"));
        search.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent event) { applyFilters(); }
            @Override public void removeUpdate(DocumentEvent event) { applyFilters(); }
            @Override public void changedUpdate(DocumentEvent event) { applyFilters(); }
        });
        JPanel filterRows = new JPanel(new BorderLayout());
        filterRows.add(filters, BorderLayout.NORTH);
        JPanel criteria = new JPanel(new java.awt.GridLayout(1, 3, 8, 0));
        addFilter(criteria, mode, "Execution mode");
        addFilter(criteria, verification, "Verification");
        addFilter(criteria, date, "Local date");
        filterRows.add(criteria, BorderLayout.SOUTH);
        add(filterRows, BorderLayout.NORTH);
        workspace.addActionListener(event -> applyFilters());
        views.addTab("Simulations", simulations);
        views.addTab("Benchmarks and comparisons", benchmarks);
        var content = new JSplitPane(JSplitPane.VERTICAL_SPLIT, views, details);
        content.setResizeWeight(0.55);
        add(content, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
        actions.add(reload);
        actions.add(export);
        actions.add(preview);
        preview.addActionListener(event -> previewReport());
        actions.add(report);
        JPanel destructive = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        destructive.add(remove);
        JPanel toolbar = new JPanel(new BorderLayout());
        toolbar.add(actions, BorderLayout.CENTER);
        toolbar.add(destructive, BorderLayout.LINE_END);
        status.getAccessibleContext().setAccessibleName("History operation status");
        JPanel footer = new JPanel(new BorderLayout(4, 4));
        footer.add(toolbar, BorderLayout.NORTH);
        footer.add(status, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);
        updateActions();
        reload.addActionListener(event -> requestReload());
        remove.addActionListener(event -> deleteSelected());
        export.addActionListener(event -> exportSelected(false));
        report.addActionListener(event -> exportSelected(true));
        views.addChangeListener(event -> updateDetails());
        simulations.onSelection(this::updateDetails);
        benchmarks.onSelection(this::updateDetails);
    }

    private void addFilter(JPanel row, JComboBox<String> control, String name) {
        control.addItem("All · " + name);
        control.getAccessibleContext().setAccessibleName(name);
        control.addActionListener(event -> applyFilters());
        row.add(control);
    }

    private static void choices(JComboBox<String> control, java.util.stream.Stream<String> values) {
        var model = new javax.swing.DefaultComboBoxModel<String>();
        model.addElement(control.getItemAt(0));
        values.filter(value -> !value.isBlank()).distinct().sorted().forEach(model::addElement);
        if (model.getIndexOf(control.getSelectedItem()) >= 0) model.setSelectedItem(control.getSelectedItem());
        control.setModel(model);
    }

    private static String localDate(HistoryRecord record) {
        return record.completedAt().atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString();
    }

    private static java.util.stream.Stream<String> statuses(HistoryRecord record) {
        return record.simulation() != null
                ? record.simulation().rows().stream().map(RecordedSimulation.Row::verification)
                : record.benchmark().rows().stream().map(RecordedBenchmark.Row::verification);
    }

    void display(List<HistoryRecord> records) {
        this.records = List.copyOf(records);
        String selection = (String) workspace.getSelectedItem();
        var choices = new java.util.ArrayList<String>();
        choices.add(ALL_WORKSPACES);
        choices.addAll(records.stream().map(HistoryRecord::workspace).distinct().sorted().toList());
        var model = new javax.swing.DefaultComboBoxModel<>(choices.toArray(String[]::new));
        model.setSelectedItem(choices.contains(selection) ? selection : ALL_WORKSPACES);
        workspace.setModel(model);
        choices(mode, records.stream().map(HistoryRecord::execution));
        choices(verification, records.stream().flatMap(RunHistoryPanel::statuses));
        choices(date, records.stream().map(RunHistoryPanel::localDate));
        applyFilters();
    }

    private void applyFilters() {
        String choice = (String) workspace.getSelectedItem();
        String query = search.getText().strip().toLowerCase(java.util.Locale.ROOT);
        var matching = records.stream()
                .filter(record -> ALL_WORKSPACES.equals(choice) || record.workspace().equals(choice))
                .filter(record -> mode.getSelectedIndex() <= 0 || record.execution().equals(mode.getSelectedItem()))
                .filter(record -> date.getSelectedIndex() <= 0 || localDate(record).equals(date.getSelectedItem()))
                .filter(record -> verification.getSelectedIndex() <= 0
                        || statuses(record).anyMatch(value -> value.equals(verification.getSelectedItem())))
                .filter(record -> matches(record, query)).toList();
        boolean filtered = mode.getSelectedIndex() > 0 || date.getSelectedIndex() > 0
                || verification.getSelectedIndex() > 0 || !query.isEmpty() || !ALL_WORKSPACES.equals(choice);
        simulations.show(matching, filtered);
        benchmarks.show(matching, filtered);
    }

    HistoryRecord selected() {
        return views.getSelectedComponent() == simulations ? simulations.selected() : benchmarks.selected();
    }

    private void updateDetails() {
        details.display(selected(), records);
        updateActions();
    }

    private void updateActions() {
        reload.setEnabled(!busy);
        boolean hasSelection = !busy && selected() != null;
        remove.setEnabled(hasSelection);
        export.setEnabled(hasSelection);
        report.setEnabled(hasSelection);
        preview.setEnabled(hasSelection);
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

    void record(HistoryRecord entry) {
        Thread.ofPlatform().name("CyberShield-history-save").start(() -> {
            try {
                store.save(entry);
                SwingUtilities.invokeLater(() -> {
                    DesktopAppearance.notifyStatus(this, entry.workspace() + " run saved", false);
                    requestReload();
                });
            } catch (IOException failure) {
                SwingUtilities.invokeLater(() -> {
                    status.setText("Could not save run history.");
                    DesktopAppearance.notifyStatus(this, status.getText(), true);
                    status.setToolTipText(failure.getMessage());
                });
            }
        });
    }

    private void previewReport() {
        var entry = selected();
        if (entry == null) return;
        perform("Preparing preview…", () -> {
            var text = new java.io.StringWriter();
            boolean summaryOnly = entry.resultRows() > 1000;
            HistoryReports.plain(text, entry, summaryOnly
                    ? new HistoryReportOptions(HistoryReportOptions.DEFAULT_TITLE, true, false) : HistoryReportOptions.DEFAULT);
            if (summaryOnly) text.append("Large run. Save the report to include all result rows.");
            return text.getBuffer().length() > 32000 ? text.getBuffer().substring(0, 32000)
                    + "\n… Preview shortened. Save the report for all rows." : text.toString();
        }, text -> {
            status.setText("Preview ready");
            var area = new javax.swing.JTextArea(text, 22, 68);
            area.setEditable(false);
            area.setCaretPosition(0);
            area.setFont(new java.awt.Font(java.awt.Font.MONOSPACED, java.awt.Font.PLAIN, 13));
            JOptionPane.showMessageDialog(this, new javax.swing.JScrollPane(area), "Plain text preview",
                    JOptionPane.PLAIN_MESSAGE);
        });
    }

    private void exportSelected(boolean asReport) {
        var entry = selected();
        if (entry == null) {
            return;
        }
        try {
            var options = asReport ? HistoryReportDialog.show(this) : null;
            if (asReport && options == null) {
                return;
            }
            var format = asReport ? options.format() : HistoryExportFile.Format.CSV;
            var chooser = new JFileChooser();
            String extension = format.extension.substring(1);
            chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(extension.toUpperCase(java.util.Locale.ROOT), extension));
            chooser.setSelectedFile(new java.io.File("cybershield-" + entry.kind().name().toLowerCase(java.util.Locale.ROOT)
                    + "-" + entry.id().toString().substring(0, 8) + format.extension));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
                return;
            }
            Path destination = HistoryExportFile.validate(chooser.getSelectedFile().toPath(), format);
            boolean replace = Files.exists(destination);
            if (replace && JOptionPane.showConfirmDialog(this, "Replace " + destination.getFileName() + "?", "Replace file",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.OK_OPTION) {
                return;
            }
            HistoryExportFile.Content content = asReport
                    ? format == HistoryExportFile.Format.MARKDOWN ? writer -> HistoryReports.markdown(writer, entry, options.options())
                            : format == HistoryExportFile.Format.TEXT ? writer -> HistoryReports.plain(writer, entry, options.options())
                            : writer -> PrintReport.history(writer, entry, options.options())
                    : switch (entry.kind()) {
                        case SIMULATION -> writer -> HistoryExports.simulationCsv(writer, entry);
                        case BENCHMARK -> writer -> HistoryExports.benchmarkCsv(writer, entry);
                        case COMPARISON -> writer -> HistoryExports.comparisonCsv(writer, entry);
                    };
            perform("Writing " + destination.getFileName() + "…",
                    () -> HistoryExportFile.write(destination, format, replace, content), path -> {
                        status.setText("Saved " + path.getFileName());
                        status.setToolTipText(path.toString());
                        DesktopAppearance.notifyStatus(this, "Export saved", false);
                    });
        } catch (IOException | IllegalArgumentException failure) {
            status.setText("Check the export settings.");
            DesktopAppearance.notifyStatus(this, status.getText(), true);
            status.setToolTipText(failure.getMessage());
        }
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
                    DesktopAppearance.notifyStatus(RunHistoryPanel.this, status.getText(), true);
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
