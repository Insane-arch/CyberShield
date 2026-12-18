package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.text.ParseException;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;

final class ComparisonDashboardPanel extends JPanel {
    private final DistributedDashboardPanel distributed;
    private final java.util.function.Consumer<HistoryRecord> historySink;
    private final ComparisonControls modes = new ComparisonControls();
    private final ComparisonService service = new ComparisonService(ProjectPaths::discover);
    private final JComboBox<CpuWorkload.Topology> topology = new JComboBox<>(CpuWorkload.Topology.values());
    private final JSpinner computers = new JSpinner(new SpinnerNumberModel(100, 3, 1000, 1));
    private final JSpinner steps = new JSpinner(new SpinnerNumberModel(99, 0, 1000, 1));
    private final JSpinner repetitions = new JSpinner(new SpinnerNumberModel(4, 1, ComparisonWorkload.MAX_REPETITIONS, 1));
    private final JSpinner workers = new JSpinner(new SpinnerNumberModel(4, 1, 32, 1));
    private final JComboBox<Integer> cudaBlock = new JComboBox<>(CudaSimulationConfig.SUPPORTED_BLOCK_SIZES.toArray(Integer[]::new));
    private final JButton compare = new JButton("Run comparison");
    private final JButton cancel = new JButton("Cancel comparison");
    private final JLabel status = new JLabel("Ready");
    private final JTabbedPane views = new JTabbedPane();
    private final java.util.List<ComparisonChart> charts = new java.util.ArrayList<>();
    private final ComparisonResultTable results = new ComparisonResultTable(ComparisonTiming.COMPUTE);
    private final ComparisonResultTable processResults = new ComparisonResultTable(ComparisonTiming.PROCESS);
    private final JTextArea output = new ExecutionLog(12, 60);
    private Thread active;
    private HistoryStore archive=HistoryStore.forUser();
    void useArchive(HistoryStore store){archive=store;}

    ComparisonDashboardPanel(DistributedDashboardPanel distributed) {
        this(distributed, ignored -> {});
    }

    ComparisonDashboardPanel(DistributedDashboardPanel distributed, java.util.function.Consumer<HistoryRecord> historySink) {
        super(new BorderLayout(8, 8));
        this.distributed = distributed;
        this.historySink = historySink;
        for (var input : java.util.List.of(computers, steps, repetitions, workers)) {
            IntegerInputs.preserveUncommittedText(input);
        }
        JPanel workload = new JPanel(new GridLayout(0, 6, 8, 4));
        field(workload, "Topology", topology);
        field(workload, "Computers", computers);
        field(workload, "Steps", steps);
        field(workload, "Scenario repetitions", repetitions);
        field(workload, "CPU workers", workers);
        field(workload, "CUDA block size", cudaBlock);
        cudaBlock.setSelectedItem(CudaSimulationConfig.DEFAULT_BLOCK_SIZE);
        JPanel header = new JPanel(new BorderLayout(6, 4));
        header.add(workload, BorderLayout.NORTH);
        DependencyDiagnostics.refreshAfterProbe(this::updateModes);
        header.add(modes, BorderLayout.CENTER);
        header.add(new JLabel("TCP endpoints and MPI ranks come from the Distributed tab."), BorderLayout.SOUTH);
        add(header, BorderLayout.NORTH);

        output.getAccessibleContext().setAccessibleName("Comparison run output");
        views.addTab("CPU and GPU", results);
        views.addTab("Distributed and MPI", processResults);
        views.addTab("Run output", new JScrollPane(output));
        addCharts(ComparisonChart.Metric.TIME);
        addCharts(ComparisonChart.Metric.SPEEDUP);
        addCharts(ComparisonChart.Metric.EFFICIENCY);
        add(views, BorderLayout.CENTER);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
        actions.add(compare);
        actions.add(cancel);
        var advise = new JButton("Execution advisor");
        actions.add(advise);
        advise.addActionListener(e -> {
            final ComparisonRequest selection;
            try { selection=request(); }
            catch (ParseException | IllegalArgumentException invalid) { status.setText(invalid.getMessage()); return; }
            advise.setEnabled(false);
            advise.setText("Checking…");
            new javax.swing.SwingWorker<String,Void>() {
                protected String doInBackground() throws Exception { return ExecutionAdvisor.advise(selection, archive); }
                protected void done() {
                    advise.setEnabled(true);
                    advise.setText("Execution advisor");
                    if (!isDisplayable() || !ComparisonDashboardPanel.this.isShowing()) return;
                    try {
                        var text=new JTextArea(get(),19,62);
                        text.setEditable(false);
                        text.setLineWrap(true);
                        text.setWrapStyleWord(true);
                        text.setCaretPosition(0);
                        javax.swing.JOptionPane.showMessageDialog(ComparisonDashboardPanel.this,new JScrollPane(text),
                                "Execution advisor",javax.swing.JOptionPane.PLAIN_MESSAGE);
                    } catch(Exception failure) {status.setText("Advisor unavailable: "+failure.getMessage());}
                }
            }.execute();
        });
        status.getAccessibleContext().setAccessibleName("Comparison execution status");
        JPanel footer = new JPanel(new BorderLayout(4, 4));
        footer.add(actions, BorderLayout.NORTH);
        footer.add(status, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);
        cancel.setEnabled(false);
        compare.addActionListener(event -> start());
        cancel.addActionListener(event -> cancelRun());
        topology.addActionListener(event -> updateModes());
        computers.addChangeListener(event -> updateComputerLimit());
        steps.addChangeListener(event -> updateModes());
        repetitions.addChangeListener(event -> updateModes());
        updateComputerLimit();
    }

    private void addCharts(ComparisonChart.Metric metric) {
        var scopes = new JTabbedPane();
        for (var scope : ComparisonTiming.values()) {
            if (scope == ComparisonTiming.GPU_TOTAL && metric != ComparisonChart.Metric.TIME) {
                continue;
            }
            var chart = new ComparisonChart(scope, metric);
            charts.add(chart);
            scopes.addTab(scope.toString(), chart);
        }
        views.addTab(metric.title, scopes);
    }

    private static void field(JPanel panel, String name, javax.swing.JComponent input) {
        JLabel label = new JLabel(name);
        label.setLabelFor(input);
        input.getAccessibleContext().setAccessibleName(name);
        panel.add(label);
        panel.add(input);
    }

    private void updateComputerLimit() {
        int limit = CpuWorkload.maximumWorkers((int) computers.getValue());
        if ((int) workers.getValue() > limit) {
            workers.setValue(limit);
        }
        ((SpinnerNumberModel) workers.getModel()).setMaximum(limit);
        updateModes();
    }

    private void updateModes() {
        modes.updateAvailability(new ComparisonWorkload((CpuWorkload.Topology) topology.getSelectedItem(),
                (int) computers.getValue(), (int) steps.getValue(), (int) repetitions.getValue()));
    }

    private ComparisonRequest request() throws ParseException {
        for (JSpinner spinner : new JSpinner[]{computers, steps, repetitions, workers}) {
            spinner.commitEdit();
        }
        var workload = new ComparisonWorkload((CpuWorkload.Topology) topology.getSelectedItem(),
                (int) computers.getValue(), (int) steps.getValue(), (int) repetitions.getValue());
        var selected = modes.selectedModes();
        return new ComparisonRequest(workload, selected, (int) workers.getValue(),
                (int) cudaBlock.getSelectedItem(), selected.contains(ComparisonMode.TCP_WORKERS) ? distributed.selectedConfiguration() : null,
                distributed.managesLocalWorkers(), selected.contains(ComparisonMode.MPI_RANKS) ? distributed.selectedMpiConfiguration() : null);
    }

    private void start() {
        final ComparisonRequest request;
        try {
            request = request();
        } catch (ParseException | IllegalArgumentException failure) {
            status.setText("Check the comparison settings.");
            DesktopAppearance.notifyStatus(this, status.getText(), true);
            views.setSelectedIndex(2);
            output.setText(failure.getMessage());
            return;
        }
        results.clear();
        processResults.clear();
        charts.forEach(ComparisonChart::clear);
        views.setSelectedIndex(2);
        output.setText("");
        status.setText("Comparing " + request.workload().tasks() + " tasks per mode…");
        compare.setEnabled(false);
        cancel.setEnabled(true);
        active = service.start(request, chunk -> SwingUtilities.invokeLater(() -> output.append(chunk)),
                result -> SwingUtilities.invokeLater(() -> complete(result)),
                failure -> SwingUtilities.invokeLater(() -> {
                    output.append(System.lineSeparator() + failure.getMessage());
                    finish(failure instanceof InterruptedException ? "Comparison cancelled." : "Comparison failed.");
                    if (!(failure instanceof InterruptedException)) {
                        DesktopAppearance.notifyStatus(this, "Comparison failed. See Run output.", true);
                    }
                }));
    }

    private void complete(ComparisonRun result) {
        results.update(result);
        processResults.update(result);
        charts.forEach(chart -> chart.update(result));
        views.setSelectedIndex(0);
        if (!result.note().isBlank()) {
            output.append(result.note() + System.lineSeparator());
        }
        historySink.accept(HistoryCapture.comparison(result));
        finish("Finished " + result.rows().size() + " selected modes.");
    }

    private void finish(String message) {
        status.setText(message);
        active = null;
        compare.setEnabled(true);
        cancel.setEnabled(false);
    }

    private void cancelRun() {
        if (active != null) {
            cancel.setEnabled(false);
            status.setText("Cancelling comparison…");
            active.interrupt();
        }
    }

    @Override public void removeNotify() {
        if (!DesktopFullscreen.changing(this)) cancelRun();
        super.removeNotify();
    }
}
