package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.table.DefaultTableModel;

import static cybershield.CudaDiagnosticResult.Check;

final class CudaDiagnosticsPanel extends JPanel {
    private final JComboBox<Check> check = new JComboBox<>(Check.values());
    private final JButton run = new JButton("Run check");
    private final JButton runAll = new JButton("Run all checks");
    private final JLabel status = new JLabel("Ready to run diagnostics.");
    private final DefaultTableModel model = new DefaultTableModel(
            new String[]{"Check", "Status", "Elapsed (ms)", "Detail"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
    };
    private final JTable table = new JTable(model);
    private final JTextArea output = new ExecutionLog(0, 0);
    private final EnumMap<Check, CudaDiagnosticResult> results = new EnumMap<>(Check.class);
    private final CudaDiagnosticService service;
    private final Consumer<Boolean> busy;
    private SwingWorker<List<CudaDiagnosticResult>, CudaDiagnosticResult> worker;

    CudaDiagnosticsPanel(ProjectPaths paths, Consumer<Boolean> busy) {
        super(new BorderLayout());
        this.service = new CudaDiagnosticService(paths);
        this.busy = busy;
        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING));
        check.getAccessibleContext().setAccessibleName("Diagnostic check");
        controls.add(check);
        controls.add(run);
        controls.add(runAll);
        add(controls, BorderLayout.NORTH);

        output.getAccessibleContext().setAccessibleName("Diagnostic output");
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(3).setPreferredWidth(360);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                showOutput();
            }
        });
        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, new JScrollPane(table), new JScrollPane(output));
        split.setResizeWeight(0.35);
        split.setDividerLocation(140);
        add(split, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        run.addActionListener(event -> start(List.of((Check) check.getSelectedItem())));
        runAll.addActionListener(event -> start(List.of(Check.values())));
    }

    void setAvailable(boolean available) {
        check.setEnabled(available);
        run.setEnabled(available);
        runAll.setEnabled(available);
    }

    private void start(List<Check> checks) {
        status.setText(checks.size() == 1 ? "Running " + checks.get(0) + "..." : "Running all diagnostics...");
        busy.accept(true);
        worker = new SwingWorker<>() {
            @Override protected List<CudaDiagnosticResult> doInBackground() throws Exception {
                var completed = new ArrayList<CudaDiagnosticResult>();
                for (Check selected : checks) {
                    if (isCancelled()) {
                        break;
                    }
                    var result = service.run(selected);
                    completed.add(result);
                    publish(result);
                }
                return List.copyOf(completed);
            }

            @Override protected void process(List<CudaDiagnosticResult> completed) {
                if (worker == this) {
                    completed.forEach(CudaDiagnosticsPanel.this::showResult);
                }
            }

            @Override protected void done() {
                try {
                    var completed = get();
                    completed.forEach(CudaDiagnosticsPanel.this::showResult);
                    if (completed.size() == 1) {
                        status.setText(completed.get(0).detail());
                    } else {
                        long passed = completed.stream().filter(r ->
                                r.status() == CudaDiagnosticResult.Status.PASSED).count();
                        long unavailable = completed.stream().filter(r ->
                                r.status() == CudaDiagnosticResult.Status.UNAVAILABLE).count();
                        status.setText(passed + " passed · " + (completed.size() - passed - unavailable)
                                + " failed · " + unavailable + " unavailable");
                    }
                } catch (CancellationException failure) {
                    status.setText("Diagnostics cancelled.");
                } catch (ExecutionException failure) {
                    status.setText("Diagnostics failed. " + failure.getCause().getMessage());
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    status.setText("Diagnostics interrupted.");
                } finally {
                    worker = null;
                    busy.accept(false);
                }
            }
        };
        worker.execute();
    }

    private void showResult(CudaDiagnosticResult result) {
        results.put(result.check(), result);
        int row = 0;
        while (row < model.getRowCount() && model.getValueAt(row, 0) != result.check()) {
            row++;
        }
        var cells = new Object[]{result.check(), result.status(), result.elapsed().toMillis(), result.detail()};
        if (row == model.getRowCount()) {
            model.addRow(cells);
        } else {
            for (int column = 1; column < cells.length; column++) {
                model.setValueAt(cells[column], row, column);
            }
        }
        table.setRowSelectionInterval(row, row);
        showOutput();
    }

    private void showOutput() {
        int row = table.getSelectedRow();
        if (row < 0) {
            output.setText("");
            return;
        }
        var result = results.get(model.getValueAt(row, 0));
        output.setText(result.detail() + System.lineSeparator() + System.lineSeparator() + result.output());
        output.setCaretPosition(0);
    }

    @Override public void removeNotify() {
        if (!DesktopFullscreen.changing(this) && worker != null) {
            worker.cancel(true);
        }
        super.removeNotify();
    }
}
