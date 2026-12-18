package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.event.KeyEvent;
import javax.swing.JButton;
import java.util.Locale;
import javax.swing.JComboBox;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SpinnerNumberModel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

final class CudaSimulationPanel extends JPanel {
    private final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 10, 8));
    private final JSpinner computers = new JSpinner(new SpinnerNumberModel(
            CudaSimulationConfig.DEFAULT_COMPUTERS, CudaSimulationConfig.MIN_COMPUTERS,
            CudaSimulationConfig.MAX_COMPUTERS, 1));
    private final JSpinner steps = new JSpinner(new SpinnerNumberModel(
            CudaSimulationConfig.DEFAULT_STEPS, CudaSimulationConfig.MIN_STEPS,
            CudaSimulationConfig.MAX_STEPS, 1));
    private final JCheckBox automaticSteps = new JCheckBox("Automatic steps", true);
    private final JComboBox<Integer> blockSize = new JComboBox<>(
            CudaSimulationConfig.SUPPORTED_BLOCK_SIZES.toArray(Integer[]::new));
    private final JLabel geometry = new JLabel();

    private final JButton run = new JButton("Run CUDA");
    private final JButton cancel = new JButton("Cancel");
    private final JLabel status = new JLabel("Ready");
    private final JProgressBar progress = new JProgressBar();
    private final JTextArea output = new ExecutionLog(0, 0);
    private final CudaExecutionController controller;

    private final JTabbedPane views = new JTabbedPane();
    private final JPanel gpuInformation = new JPanel(new BorderLayout());
    private final ProjectPaths paths;
    private boolean ready;
    private final CudaResultsPanel results = new CudaResultsPanel();
    private final CudaPerformancePanel performance = new CudaPerformancePanel();
    private final CudaBenchmarkPanel benchmarks;
    private final CudaDiagnosticsPanel diagnostics;

    private void updateSteps() {
        boolean automatic = automaticSteps.isSelected();
        if (automatic) {
            steps.setValue(CudaSimulationConfig.recommendedSteps((int) computers.getValue()));
        }
        steps.setEnabled(automaticSteps.isEnabled() && !automatic);
    }
    private CudaSimulationConfig configuration() {
        return new CudaSimulationConfig((int) computers.getValue(), (int) steps.getValue(),
                (int) blockSize.getSelectedItem());
    }

    private void updateGeometry() {
        var config = configuration();
        geometry.setText(String.format(Locale.ROOT, "%,d %s × %d threads · %,d unused",
                config.gpuBlocks(), config.gpuBlocks() == 1 ? "block" : "blocks", config.blockSize(), config.unusedThreads()));
        geometry.setToolTipText("A partial final block may contain threads outside the simulated network.");
    }

    private final java.util.function.Consumer<HistoryRecord> history;

    CudaSimulationPanel(ProjectPaths paths) {
        this(paths, ignored -> {});
    }

    CudaSimulationPanel(ProjectPaths paths, java.util.function.Consumer<HistoryRecord> history) {
        super(new BorderLayout());
        this.paths = paths;
        this.history = history;
        controller = new CudaExecutionController(new CudaSimulationService(paths));
        benchmarks = new CudaBenchmarkPanel(paths, this::benchmarkWorkload,
                benchmarking -> updateControls(!benchmarking), history);
        diagnostics = new CudaDiagnosticsPanel(paths, checking -> updateControls(!checking));
        IntegerInputs.preserveUncommittedText(computers);
        IntegerInputs.preserveUncommittedText(steps);
        JLabel computerLabel = new JLabel("Computers");
        computerLabel.setLabelFor(computers);
        computerLabel.setDisplayedMnemonic(KeyEvent.VK_C);
        controls.setBorder(javax.swing.BorderFactory.createTitledBorder("Network workload and launch"));
        controls.add(computerLabel);
        controls.add(computers);
        JLabel stepLabel = new JLabel("Steps");
        stepLabel.setLabelFor(steps);
        stepLabel.setDisplayedMnemonic(KeyEvent.VK_S);
        automaticSteps.setMnemonic(KeyEvent.VK_A);
        controls.add(stepLabel);
        controls.add(steps);
        controls.add(automaticSteps);
        automaticSteps.addActionListener(event -> updateSteps());
        computers.addChangeListener(event -> updateSteps());
        updateSteps();
        blockSize.setSelectedItem(CudaSimulationConfig.DEFAULT_BLOCK_SIZE);
        JLabel blockLabel = new JLabel("Threads per block");
        blockLabel.setLabelFor(blockSize);
        blockLabel.setDisplayedMnemonic(KeyEvent.VK_B);
        controls.add(blockLabel);
        controls.add(blockSize);
        var actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 10, 4));
        actions.add(geometry);
        computers.addChangeListener(event -> updateGeometry());
        blockSize.addActionListener(event -> updateGeometry());
        updateGeometry();
        run.setMnemonic(KeyEvent.VK_R);
        cancel.setMnemonic(KeyEvent.VK_X);
        actions.add(run);
        actions.add(cancel);
        DependencyDiagnostics.enable(run, true);
        run.addActionListener(event -> runSimulation());
        cancel.addActionListener(event -> cancelSimulation());
        updateControls(true);
        if (!java.nio.file.Files.isRegularFile(paths.getCudaContainmentExecutable())) {
            status.setText("CUDA build missing. See Help → Test guide for build commands.");
        }
        var header = new JPanel(new BorderLayout(0, 4));
        header.add(controls, BorderLayout.NORTH);
        header.add(actions, BorderLayout.CENTER);
        add(header, BorderLayout.NORTH);
        output.setText("Run CUDA to compare the CPU reference with each GPU scenario.\n"
                + "Open GPU information to check the device, or Diagnostics to troubleshoot setup.");
        output.getAccessibleContext().setAccessibleName("CUDA process output");
        views.addTab("Run output", new JScrollPane(output));
        views.addTab("Results", results);
        views.addTab("Performance", performance);
        views.addTab("Benchmarks", benchmarks);
        gpuInformation.add(new JLabel("GPU information loads when the CUDA workspace is idle."));
        views.addTab("GPU information", gpuInformation);
        views.addChangeListener(event -> loadGpuInformation());
        views.addTab("Diagnostics", diagnostics);
        add(views, BorderLayout.CENTER);
        JPanel footer = new JPanel(new BorderLayout(8, 0));
        footer.add(status, BorderLayout.CENTER);
        progress.setVisible(false);
        progress.getAccessibleContext().setAccessibleName("CUDA execution in progress");
        footer.add(progress, BorderLayout.LINE_END);
        add(footer, BorderLayout.SOUTH);
    }

    private void runSimulation() {
        try {
            IntegerInputs.commit(computers, "Computer count");
            if (!automaticSteps.isSelected()) {
                IntegerInputs.commit(steps, "Simulation steps");
            }
            var config = configuration();
            output.setText("");
            results.clearResult();
            performance.clearData();
            views.setSelectedIndex(0);
            controller.start(config, output::append, (result, failure) -> {
                if (result != null) {
                    results.showResult(CudaResultPresentation.from(result));
                    performance.showData(CudaPerformanceData.from(result));
                    history.accept(ExternalHistoryCapture.cudaSimulation(result));
                    if (views.getSelectedIndex() == 0) {
                        views.setSelectedComponent(results);
                    }
                }
                progress.setIndeterminate(false);
                progress.setVisible(false);
                status.setText(switch (controller.state()) {
                    case SUCCEEDED -> "CPU/GPU verification passed.";
                    case CANCELLED -> "CUDA simulation cancelled.";
                    default -> CudaFailureFeedback.summary(failure);
                });
                if (failure != null && controller.state() == CudaExecutionController.State.FAILED) {
                    DesktopAppearance.notifyStatus(this, "CUDA execution failed. See Run output.", true);
                    output.append(System.lineSeparator() + CudaFailureFeedback.detail(failure));
                    status.setToolTipText(status.getText());
                }
                updateControls(true);
            });
            updateControls(false);
            status.setText("Running CUDA simulation...");
            status.setToolTipText(null);
            progress.setVisible(true);
            progress.setIndeterminate(true);
        } catch (IllegalArgumentException failure) {
            status.setText(failure.getMessage());
            DesktopAppearance.notifyStatus(this, "Check the CUDA configuration.", true);
        }
    }

    private CudaSimulationConfig benchmarkWorkload() {
        IntegerInputs.commit(computers, "Computer count");
        int count = (int) computers.getValue();
        return new CudaSimulationConfig(count, CudaSimulationConfig.recommendedSteps(count),
                (int) blockSize.getSelectedItem());
    }

    private void cancelSimulation() {
        if (controller.cancel()) {
            cancel.setEnabled(false);
            status.setText("Cancelling CUDA simulation...");
        }
    }

    private void loadGpuInformation() {
        if (ready && views.getSelectedComponent() == gpuInformation
                && !(gpuInformation.getComponent(0) instanceof CudaDeviceInfoPanel)) {
            gpuInformation.removeAll();
            gpuInformation.add(new CudaDeviceInfoPanel(paths));
            gpuInformation.revalidate();
            gpuInformation.repaint();
        }
    }

    private void updateControls(boolean ready) {
        this.ready = ready;
        computers.setEnabled(ready);
        automaticSteps.setEnabled(ready);
        steps.setEnabled(ready && !automaticSteps.isSelected());
        blockSize.setEnabled(ready);
        DependencyDiagnostics.enable(run, ready);
        cancel.setEnabled(controller.state() == CudaExecutionController.State.RUNNING);
        benchmarks.setAvailable(ready);
        diagnostics.setAvailable(ready);
        loadGpuInformation();
    }

    @Override
    public void removeNotify() {
        if (!DesktopFullscreen.changing(this)) cancelSimulation();
        super.removeNotify();
    }
}
