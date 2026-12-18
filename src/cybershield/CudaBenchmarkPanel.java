package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingWorker;

final class CudaBenchmarkPanel extends JPanel {
    private final JSpinner warmups = new JSpinner(new SpinnerNumberModel(CudaBenchmarkConfig.DEFAULT_WARMUPS,
            0, CudaBenchmarkConfig.MAX_WARMUPS, 1));
    private final JSpinner trials = new JSpinner(new SpinnerNumberModel(CudaBenchmarkConfig.DEFAULT_TRIALS,
            1, CudaBenchmarkConfig.MAX_TRIALS, 1));
    private final JButton run = new JButton("Run benchmark");
    private final JTextArea output = new ExecutionLog(0, 0);
    private final JTabbedPane views = new JTabbedPane();
    private final CudaTrialPanel trialPanel = new CudaTrialPanel();
    private final CudaSummaryPanel summaryPanel = new CudaSummaryPanel();
    private final CudaBlockSweepPanel blockSweep;
    private final CudaMemoryDashboard memory;
    private final JProgressBar progressBar = new JProgressBar();
    private final JLabel status = new JLabel("Benchmark uses the selected network and a full propagation budget.");
    private final ProjectPaths paths;
    private final CudaBenchmarkService service;
    private final Supplier<CudaSimulationConfig> workload;
    private final Consumer<Boolean> busy;
    private SwingWorker<NativeProcessResult, String> worker;

    private final Consumer<HistoryRecord> history;

    CudaBenchmarkPanel(ProjectPaths paths, Supplier<CudaSimulationConfig> workload, Consumer<Boolean> busy) {
        this(paths, workload, busy, ignored -> {});
    }

    CudaBenchmarkPanel(ProjectPaths paths, Supplier<CudaSimulationConfig> workload, Consumer<Boolean> busy,
                       Consumer<HistoryRecord> history) {
        super(new BorderLayout(8, 8));
        this.history = history;
        this.paths = paths;
        this.service = new CudaBenchmarkService(paths);
        this.workload = workload;
        this.busy = busy;
        blockSweep = new CudaBlockSweepPanel(paths, busy, history);
        memory = new CudaMemoryDashboard(paths, busy);
        IntegerInputs.preserveUncommittedText(warmups);
        IntegerInputs.preserveUncommittedText(trials);

        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 10, 8));
        var warmupLabel = new JLabel("Warm-ups");
        warmupLabel.setLabelFor(warmups);
        controls.add(warmupLabel);
        controls.add(warmups);
        var trialLabel = new JLabel("Measured trials");
        trialLabel.setLabelFor(trials);
        controls.add(trialLabel);
        controls.add(trials);
        controls.add(run);
        add(controls, BorderLayout.NORTH);
        output.getAccessibleContext().setAccessibleName("CUDA benchmark output");
        views.addTab("Run output", new JScrollPane(output));
        views.addTab("Measured trials", trialPanel);
        views.addTab("Statistics", summaryPanel);
        views.addTab("Optimization", new CudaOptimizationPanel());
        views.addTab("Block sizes", blockSweep);
        views.addTab("Memory optimization", memory);
        views.addChangeListener(event -> controls.setVisible(views.getSelectedComponent() != blockSweep
                && views.getSelectedComponent() != memory));
        add(views, BorderLayout.CENTER);
        status.setBorder(BorderFactory.createEmptyBorder(0, 8, 6, 8));
        var footer = new JPanel(new BorderLayout(8, 0));
        progressBar.setVisible(false);
        progressBar.setStringPainted(true);
        progressBar.getAccessibleContext().setAccessibleName("Completed CUDA benchmark executions");
        footer.add(progressBar, BorderLayout.LINE_END);
        footer.add(status, BorderLayout.CENTER);
        add(footer, BorderLayout.SOUTH);
        DependencyDiagnostics.enable(run, true);
        run.addActionListener(event -> start());
    }

    void setAvailable(boolean available) {
        DependencyDiagnostics.enable(run, available);
        warmups.setEnabled(available);
        trials.setEnabled(available);
        blockSweep.setAvailable(available);
        memory.setAvailable(available);
    }

    private void start() {
        try {
            IntegerInputs.commit(warmups, "Warm-up count");
            IntegerInputs.commit(trials, "Measured trial count");
            var selected = workload.get();
            String prefix = "cuda-benchmark-" + UUID.randomUUID();
            var trialCsv = paths.getOutputDirectory().resolve(prefix + "-trials.csv");
            var summaryCsv = paths.getOutputDirectory().resolve(prefix + "-summary.csv");
            var config = new CudaBenchmarkConfig(selected.computers(), selected.blockSize(),
                    (int) warmups.getValue(), (int) trials.getValue(),
                    Optional.of(trialCsv), Optional.of(summaryCsv));
            output.setText("");
            views.setSelectedIndex(0);
            status.setText("Benchmarking " + config.computers() + " computers for " + config.steps() + " steps...");
            var progress = new CudaBenchmarkProgress(config);
            progressBar.setMaximum(config.totalExecutions());
            progressBar.setValue(0);
            progressBar.setString("0 / " + config.totalExecutions());
            progressBar.setVisible(true);
            busy.accept(true);
            worker = service.start(config, chunk -> {
                if (worker != null) {
                    output.append(chunk);
                    progress.accept(chunk);
                    progressBar.setValue(progress.completed());
                    progressBar.setString(progress.completed() + " / " + config.totalExecutions());
                    status.setText(progress.description());
                }
            }, (result, failure) -> {
                worker = null;
                progressBar.setVisible(false);
                if (failure == null) {
                    output.setText(result.getStandardOutput());
                    trialPanel.openCsv(trialCsv, measured -> history.accept(ExternalHistoryCapture.cudaBenchmark(config, measured)));
                    summaryPanel.openCsv(summaryCsv);
                    status.setText("Benchmark verified. Trial and summary CSV files were saved in out.");
                } else {
                    status.setText(CudaFailureFeedback.summary(failure));
                    output.append(System.lineSeparator() + CudaFailureFeedback.detail(failure));
                }
                busy.accept(false);
            });
        } catch (IllegalArgumentException failure) {
            status.setText(failure.getMessage());
        }
    }

    @Override public void removeNotify() {
        if (!DesktopFullscreen.changing(this) && worker != null) {
            worker.cancel(true);
        }
        super.removeNotify();
    }
}
