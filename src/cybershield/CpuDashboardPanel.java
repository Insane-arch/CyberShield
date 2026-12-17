package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BoxLayout;
import java.nio.file.Path;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTabbedPane;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

final class CpuDashboardPanel extends JPanel {
    private final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final JComboBox<CpuExecutionResult.Mode> mode = new JComboBox<>(CpuExecutionResult.Mode.values());
    private final JPanel workloadControls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final JComboBox<CpuWorkload.Topology> topology = new JComboBox<>(CpuWorkload.Topology.values());
    private final JComboBox<CpuWorkload.Defence> defence = new JComboBox<>(CpuWorkload.Defence.values());
    private final JSpinner computers = new JSpinner(new SpinnerNumberModel(65, CpuWorkload.MIN_COMPUTERS,
            CpuWorkload.MAX_COMPUTERS, 1));
    private final JSpinner steps = new JSpinner(new SpinnerNumberModel(32, 0, CpuWorkload.MAX_STEPS, 1));
    private final JSpinner workers = new JSpinner(new SpinnerNumberModel(3, 1, 32, 1));
    private final JTextField benchmarkWorkers = new JTextField("1,2,4", 8);
    private final JButton run = new JButton("Run CPU simulation");
    private final JButton export = new JButton("Export CPU benchmark CSV");
    private final JButton benchmark = new JButton("Run CPU benchmark");
    private final JButton cancel = new JButton("Cancel CPU run");
    private final JSpinner warmups = new JSpinner(new SpinnerNumberModel(1, 0, CpuBenchmarkConfig.MAX_WARMUPS, 1));
    private final JSpinner trials = new JSpinner(new SpinnerNumberModel(3, 1, CpuBenchmarkConfig.MAX_TRIALS, 1));
    private final JTabbedPane views = new JTabbedPane();
    private final DefaultTableModel history = readOnly(new String[]{"Step", "New compromises", "Compromised", "Healthy"},
            new Class<?>[]{Integer.class, Integer.class, Integer.class, Integer.class});
    private final DefaultTableModel states = readOnly(new String[]{"Computer", "Compromised", "Isolated", "Protected"},
            new Class<?>[]{Integer.class, Boolean.class, Boolean.class, Boolean.class});
    private final JScrollPane historyView = table(history, "CPU simulation step history");
    private final NetworkDiagramPanel diagram = new NetworkDiagramPanel();
    private final JScrollPane diagramView = new JScrollPane(diagram);
    private final JScrollPane statesView = table(states, "CPU simulation final states");
    private final CpuBenchmarkTable timings = new CpuBenchmarkTable("CPU step benchmark timing");
    private final JScrollPane timingView = new JScrollPane(timings);
    private final CpuBenchmarkTable scheduling = new CpuBenchmarkTable("CPU scenario scheduling benchmarks");
    private final javax.swing.JProgressBar progress = new javax.swing.JProgressBar();
    private final JLabel status = new JLabel("CPU execution workspace");

    private Thread worker;
    private boolean stopping;
    private boolean writing;
    private CpuExecutionResult latestSimulation;
    private CpuBenchmarkResult latestBenchmark;

    private final java.util.function.Consumer<HistoryRecord> historySink;

    CpuDashboardPanel() {
        this(ignored -> {});
    }

    CpuDashboardPanel(java.util.function.Consumer<HistoryRecord> historySink) {
        super(new BorderLayout(8, 8));
        this.historySink = historySink;
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        getAccessibleContext().setAccessibleName("CPU parallelism workspace");
        addLabeled(controls, "Execution mode", mode);
        addLabeled(controls, "Simulation workers", workers);
        controls.setBorder(BorderFactory.createTitledBorder("Interactive execution"));
        workloadControls.setBorder(BorderFactory.createTitledBorder("Shared workload"));
        benchmarkWorkers.setToolTipText("Enter distinct worker counts separated by commas.");
        mode.addActionListener(event -> updateWorkers());
        updateWorkers();
        addLabeled(workloadControls, "Topology", topology);
        addLabeled(workloadControls, "Computers", computers);
        addLabeled(workloadControls, "Simulation steps", steps);
        addLabeled(workloadControls, "Defence", defence);
        for (var input : java.util.List.of(computers, steps, workers, warmups, trials)) {
            IntegerInputs.preserveUncommittedText(input);
        }
        computers.addChangeListener(event -> {
            int maximum = CpuWorkload.maximumWorkers((int) computers.getValue());
            var workerModel = (SpinnerNumberModel) workers.getModel();
            if ((int) workers.getValue() > maximum) {
                workers.setValue(maximum);
            }
            workerModel.setMaximum(maximum);
        });
        var header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(workloadControls);
        header.add(controls);
        var benchmarkInputs = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
        benchmarkInputs.setBorder(BorderFactory.createTitledBorder("Benchmark configuration"));
        addLabeled(benchmarkInputs, "Worker counts", benchmarkWorkers);
        addLabeled(benchmarkInputs, "Benchmark warm-ups", warmups);
        addLabeled(benchmarkInputs, "Measured trials", trials);
        header.add(benchmarkInputs);
        var actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
        actions.add(run);
        actions.add(benchmark);
        actions.add(cancel);
        actions.add(export);
        export.setEnabled(false);
        export.addActionListener(event -> chooseExport());
        header.add(actions);
        run.addActionListener(event -> startSimulation());
        benchmark.addActionListener(event -> startBenchmark());
        cancel.addActionListener(event -> cancel());
        cancel.setEnabled(false);
        add(header, BorderLayout.NORTH);
        views.addTab("Simulation steps", historyView);
        views.addTab("Final states", statesView);
        diagram.getAccessibleContext().setAccessibleName("CPU final network diagram");
        JPanel topologyView = new JPanel(new BorderLayout(0, 4));
        topologyView.add(diagram.createControls(), BorderLayout.NORTH);
        topologyView.add(diagramView, BorderLayout.CENTER);
        views.addTab("Network diagram", topologyView);
        views.addTab("Step benchmark", timingView);
        views.addTab("Scheduling benchmark", new JScrollPane(scheduling));
        add(views, BorderLayout.CENTER);
        var footer = new JPanel(new BorderLayout(8, 0));
        footer.add(status, BorderLayout.CENTER);
        progress.setVisible(false);
        progress.getAccessibleContext().setAccessibleName("CPU operation in progress");
        footer.add(progress, BorderLayout.LINE_END);
        add(footer, BorderLayout.SOUTH);
    }

    private static DefaultTableModel readOnly(String[] columns, Class<?>[] types) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) { return types[column]; }
        };
    }

    private static JScrollPane table(DefaultTableModel model, String name) {
        var table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName(name);
        return new JScrollPane(table);
    }

    private void showSimulation(CpuExecutionResult result) {
        history.setRowCount(0);
        for (var step : result.history()) {
            history.addRow(new Object[]{step.step(), step.newlyCompromised(), step.totalCompromised(), step.healthy()});
        }
        states.setRowCount(0);
        for (var state : result.states()) {
            states.addRow(new Object[]{state.id(), state.compromised(), state.isolated(), state.protectedNode()});
        }
        String topologyName = result.workload().topology().toString();
        if (result.workload().computers() > NetworkDiagramPanel.MAX_VISIBLE_COMPUTERS) {
            diagram.showOversized(result.workload().computers(), topologyName);
        } else {
            var network = result.workload().createNetwork();
            for (var state : result.states()) {
                if (state.compromised()) network.getComputer(state.id()).compromise();
            }
            diagram.showNetwork(network, topologyName);
        }
        historyView.setBorder(BorderFactory.createTitledBorder(result.mode() + " · "
                + result.compromisedCount() + " of " + result.workload().computers() + " compromised · "
                + String.format(java.util.Locale.ROOT, "%.3f ms", result.elapsedNanos() / 1_000_000.0)));
        views.setSelectedComponent(historyView);
    }

    private void startSimulation() {
        try {
            var workload = workload();
            var selection = (CpuExecutionResult.Mode) mode.getSelectedItem();
            stopping = false;
            worker = CpuBackgroundExecution.start(workload, selection, outcome -> {
                if (outcome.failure() == null && !stopping) {
                    latestSimulation = outcome.result();
                    showSimulation(latestSimulation);
                    historySink.accept(HistoryCapture.cpuSimulation(latestSimulation));
                }
                finish(outcome.failure(), outcome.result() == null ? "" :
                        "CPU simulation finished with " + outcome.result().compromisedCount() + " compromised computers.");
            });
            status.setText("Running CPU simulation...");
            setRunning(true);
        } catch (IllegalArgumentException failure) {
            status.setText(failure.getMessage());
            DesktopAppearance.notifyStatus(this, "Check the CPU configuration.", true);
        }
    }

    private void startBenchmark() {
        try {
            IntegerInputs.commit(warmups, "Benchmark warm-up count");
            IntegerInputs.commit(trials, "Measured trial count");
            var plan = new CpuBenchmarkPlan(workload(), new CpuBenchmarkConfig(
                    IntegerInputs.parseSelections(benchmarkWorkers.getText()),
                    (int) warmups.getValue(), (int) trials.getValue()));
            stopping = false;
            worker = CpuBackgroundExecution.benchmark(plan, outcome -> {
                if (outcome.failure() == null && !stopping) {
                    latestBenchmark = outcome.result();
                    timings.showResult(latestBenchmark, CpuTimingSeries.Kind.STEP);
                    scheduling.showResult(latestBenchmark, CpuTimingSeries.Kind.SCENARIO_BATCH);
                    views.setSelectedComponent(timingView);
                    historySink.accept(HistoryCapture.cpuBenchmark(latestBenchmark));
                }
                finish(outcome.failure(), outcome.result() == null ? "" :
                        outcome.result().series().size() + " verified CPU timing series.");
            });
            status.setText("Running CPU benchmark...");
            setRunning(true);
        } catch (IllegalArgumentException failure) {
            status.setText(failure.getMessage());
            DesktopAppearance.notifyStatus(this, "Check the CPU configuration.", true);
        }
    }

    private void finish(Exception failure, String success) {
        worker = null;
        if (stopping || failure instanceof InterruptedException) {
            status.setText("CPU run cancelled.");
        } else if (failure != null) {
            status.setText("CPU run failed. " + failure.getMessage());
            DesktopAppearance.notifyStatus(this, "CPU operation failed. See CPU parallelism.", true);
        } else {
            status.setText(success);
            if (writing) DesktopAppearance.notifyStatus(this, success, false);
        }
        writing = false;
        setRunning(false);
    }

    private void setRunning(boolean active) {
        progress.setIndeterminate(active);
        progress.setVisible(active);
        run.setEnabled(!active);
        benchmark.setEnabled(!active);
        cancel.setEnabled(active && !stopping && !writing);
        export.setEnabled(!active && latestBenchmark != null);
        for (var input : java.util.List.of(computers, steps, mode, topology, defence, benchmarkWorkers, warmups, trials)) {
            input.setEnabled(!active);
        }
        updateWorkers();
    }

    private void chooseExport() {
        var chooser = new JFileChooser(Path.of("out").toFile());
        chooser.setSelectedFile(Path.of("out", "cpu-benchmark.csv").toFile());
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            exportBenchmark(chooser.getSelectedFile().toPath());
        }
    }

    void exportBenchmark(Path destination) {
        if (worker != null || latestBenchmark == null) {
            return;
        }
        writing = true;
        stopping = false;
        worker = CpuBackgroundExecution.export(destination, latestBenchmark,
                outcome -> finish(outcome.failure(), "CPU benchmark CSV exported."));
        status.setText("Writing CPU benchmark CSV...");
        setRunning(true);
    }

    private void cancel() {
        if (worker != null && !stopping && !writing) {
            stopping = true;
            cancel.setEnabled(false);
            status.setText("Cancelling CPU run...");
            worker.interrupt();
        }
    }

    @Override public void removeNotify() {
        if (!DesktopFullscreen.changing(this)) cancel();
        super.removeNotify();
    }

    CpuWorkload workload() {
        IntegerInputs.commit(computers, "Computer count");
        IntegerInputs.commit(steps, "Simulation steps");
        boolean sequential = mode.getSelectedItem() == CpuExecutionResult.Mode.SEQUENTIAL;
        if (!sequential) {
            IntegerInputs.commit(workers, "Simulation workers");
        }
        return new CpuWorkload((CpuWorkload.Topology) topology.getSelectedItem(), (int) computers.getValue(),
                (int) steps.getValue(), (CpuWorkload.Defence) defence.getSelectedItem(),
                sequential ? 1 : (int) workers.getValue());
    }

    private void updateWorkers() {
        workers.setEnabled(worker == null && mode.getSelectedItem() != CpuExecutionResult.Mode.SEQUENTIAL);
    }

    private static void addLabeled(JPanel panel, String caption, javax.swing.JComponent control) {
        var label = new JLabel(caption);
        label.setLabelFor(control);
        panel.add(label);
        panel.add(control);
    }
}
