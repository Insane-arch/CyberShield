package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JProgressBar;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.JTextField;

final class CudaBlockSweepPanel extends JPanel {
    private final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final JTextField computerCounts = new JTextField("129", 13);
    private final JPanel blockControls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final Map<Integer, JCheckBox> blockChoices = new LinkedHashMap<>();
    private final JSpinner warmups = new JSpinner(new SpinnerNumberModel(1, 0, CudaBenchmarkConfig.MAX_WARMUPS, 1));
    private final JSpinner trials = new JSpinner(new SpinnerNumberModel(3, 1, CudaBenchmarkConfig.MAX_TRIALS, 1));
    private final JButton cancel = new JButton("Cancel sweep");
    private final JButton run = new JButton("Run block-size sweep");
    private final JProgressBar progress = new JProgressBar();
    private final CudaBlockSweepTable resultTable = new CudaBlockSweepTable();
    private final JLabel resultSummary = new JLabel("Run a sweep to compare block sizes.");
    private final JPanel body = new JPanel(new BorderLayout(8, 0));
    private final JTextArea errors = new JTextArea(4, 50);
    private final JScrollPane errorView = new JScrollPane(errors);
    private final JLabel status = new JLabel("Block-size benchmark setup");

    private final ProjectPaths paths;
    private final Consumer<Boolean> busy;
    private Thread worker;
    private boolean cancelRequested;
    private CompletedSweep latest;

    private record CompletedSweep(CudaBlockSweepResult result, List<CudaBenchmarkSummary> summaries) {
        CompletedSweep(CudaBlockSweepResult result) {
            this(result, result.summaries());
        }
    }

    CudaBlockSweepPanel(ProjectPaths paths, Consumer<Boolean> busy) {
        super(new BorderLayout(8, 8));
        this.paths = paths;
        this.busy = busy;
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        getAccessibleContext().setAccessibleName("CUDA block-size benchmark workspace");
        var label = new JLabel("Chain sizes");
        label.setLabelFor(computerCounts);
        computerCounts.setToolTipText("Enter computer counts separated by commas, for example 129, 1000.");
        controls.add(label);
        controls.add(computerCounts);
        addSpinner(warmups, "Sweep warm-ups");
        addSpinner(trials, "Sweep measured trials");
        controls.add(run);
        controls.add(cancel);
        cancel.setEnabled(false);
        cancel.addActionListener(event -> cancel());
        run.addActionListener(event -> start());
        blockControls.add(new JLabel("Threads per block"));
        for (int size : CudaSimulationConfig.SUPPORTED_BLOCK_SIZES) {
            var choice = new JCheckBox(Integer.toString(size), true);
            blockChoices.put(size, choice);
            blockControls.add(choice);
        }
        var header = new JPanel(new GridLayout(0, 1));
        header.add(controls);
        header.add(blockControls);
        add(header, BorderLayout.NORTH);
        errors.setEditable(false);
        errors.getAccessibleContext().setAccessibleName("Block-size benchmark failure details");
        body.add(resultSummary, BorderLayout.NORTH);
        body.add(new JScrollPane(resultTable), BorderLayout.CENTER);
        body.add(errorView, BorderLayout.SOUTH);
        errorView.setVisible(false);
        add(body, BorderLayout.CENTER);
        var footer = new JPanel(new BorderLayout(8, 0));
        footer.add(status, BorderLayout.CENTER);
        progress.setStringPainted(true);
        progress.setVisible(false);
        progress.getAccessibleContext().setAccessibleName("Block-size sweep progress");
        footer.add(progress, BorderLayout.LINE_END);
        add(footer, BorderLayout.SOUTH);
    }

    private void start() {
        CudaBlockSweepConfig config;
        try {
            config = configuration();
        } catch (IllegalArgumentException failure) {
            status.setText(failure.getMessage());
            return;
        }
        cancelRequested = false;
        errors.setText("");
        errorView.setVisible(false);
        status.setText("Checking CUDA device and starting the sweep...");
        progress.setVisible(true);
        progress.setIndeterminate(true);
        progress.setString("Checking CUDA device");
        worker = new Thread(() -> execute(config), "CyberShield-CUDA-Block-Sweep");
        setAvailable(false);
        busy.accept(true);
        worker.start();
    }

    private void execute(CudaBlockSweepConfig config) {
        try {
            var device = CudaBlockHardware.activeDevice(paths);
            var plan = CudaBlockSweepPlan.create(config, device);
            var result = new CudaBlockSweepService(paths).run(plan,
                    update -> SwingUtilities.invokeLater(() -> showProgress(update)));
            var completed = new CompletedSweep(result);
            SwingUtilities.invokeLater(() -> finish(completed, null));
        } catch (Exception failure) {
            if (failure instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            SwingUtilities.invokeLater(() -> finish(null, failure));
        }
    }

    private void showProgress(CudaBlockSweepService.Progress update) {
        if (cancelRequested || worker == null) {
            return;
        }
        progress.setIndeterminate(false);
        progress.setMaximum(update.total());
        progress.setValue(update.completed());
        progress.setString(update.completed() + " / " + update.total());
        status.setText(update.workload().computers() + " computers, " + update.workload().blockSize()
                + " threads per block · " + update.phase() + " " + update.number());
    }

    private void finish(CompletedSweep result, Exception failure) {
        progress.setIndeterminate(false);
        progress.setVisible(false);
        worker = null;
        if (cancelRequested) {
            status.setText("Block-size sweep cancelled.");
        } else if (failure == null) {
            showResult(result);
            status.setText("Block-size sweep verified.");
        } else {
            status.setText("Sweep failed. " + CudaFailureFeedback.summary(failure));
            errors.setText(CudaFailureFeedback.detail(failure));
            errors.setCaretPosition(0);
            errorView.setVisible(true);
        }
        setAvailable(true);
        busy.accept(false);
    }

    private void showResult(CompletedSweep result) {
        latest = result;
        resultTable.showResult(result.summaries(), result.result().launchGeometries());
        resultSummary.setText(latest.summaries().size() + " configurations · "
                + latest.result().measuredTrials().size() + " measured trials");
    }

    void setAvailable(boolean available) {
        boolean editable = available && worker == null;
        run.setEnabled(editable);
        cancel.setEnabled(worker != null && !cancelRequested);
        computerCounts.setEnabled(editable);
        warmups.setEnabled(editable);
        trials.setEnabled(editable);
        blockChoices.values().forEach(choice -> choice.setEnabled(editable));
    }

    private void cancel() {
        if (worker != null && !cancelRequested) {
            cancelRequested = true;
            cancel.setEnabled(false);
            status.setText("Cancelling block-size sweep...");
            worker.interrupt();
        }
    }

    @Override public void removeNotify() {
        cancel();
        super.removeNotify();
    }

    private CudaBlockSweepConfig configuration() {
        CudaIntegerInput.commit(warmups, "Warm-up count");
        CudaIntegerInput.commit(trials, "Measured trial count");
        return new CudaBlockSweepConfig(selectedComputerCounts(), selectedBlockSizes(),
                (int) warmups.getValue(), (int) trials.getValue());
    }

    private void addSpinner(JSpinner spinner, String caption) {
        CudaIntegerInput.preserveUncommittedText(spinner);
        var label = new JLabel(caption);
        label.setLabelFor(spinner);
        controls.add(label);
        controls.add(spinner);
    }

    List<Integer> selectedBlockSizes() {
        return blockChoices.entrySet().stream().filter(entry -> entry.getValue().isSelected())
                .map(Map.Entry::getKey).toList();
    }

    List<Integer> selectedComputerCounts() {
        return CudaBlockSweepConfig.parseSelections(computerCounts.getText());
    }
}
