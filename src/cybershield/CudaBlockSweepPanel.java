package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.List;
import java.nio.file.Path;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JProgressBar;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.JTextField;

final class CudaBlockSweepPanel extends JPanel {
    private final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final JTextField computerCounts = new JTextField("129", 13);
    private final JPanel blockControls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final Map<Integer, JCheckBox> blockChoices = new LinkedHashMap<>();
    private final JSpinner warmups = new JSpinner(new SpinnerNumberModel(1, 0, CudaBenchmarkConfig.MAX_WARMUPS, 1));
    private final JSpinner trials = new JSpinner(new SpinnerNumberModel(3, 1, CudaBenchmarkConfig.MAX_TRIALS, 1));
    private final JButton open = new JButton("Import CSV bundle");
    private final JButton export = new JButton("Export CSV bundle");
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
    private SwingWorker<CompletedSweep, Void> fileWorker;

    private record CompletedSweep(CudaBlockSweepResult result, List<CudaBenchmarkSummary> summaries) {
        CompletedSweep(CudaBlockSweepResult result) {
            this(result, result.summaries());
        }
    }

    private final Consumer<HistoryRecord> history;

    CudaBlockSweepPanel(ProjectPaths paths, Consumer<Boolean> busy) {
        this(paths, busy, ignored -> {});
    }

    CudaBlockSweepPanel(ProjectPaths paths, Consumer<Boolean> busy, Consumer<HistoryRecord> history) {
        super(new BorderLayout(8, 8));
        this.history = history;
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
        var actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
        actions.add(run);
        actions.add(cancel);
        actions.add(open);
        actions.add(export);
        export.setEnabled(false);
        open.addActionListener(event -> chooseImport());
        export.addActionListener(event -> chooseExport());
        cancel.setEnabled(false);
        cancel.addActionListener(event -> cancel());
        DependencyDiagnostics.enable(run, true);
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
        header.add(actions);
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
            history.accept(ExternalHistoryCapture.blockSweep(result.result()));
        } else {
            showFailure("Sweep failed.", failure);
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
        boolean editable = available && worker == null && fileWorker == null;
        DependencyDiagnostics.enable(run, editable);
        open.setEnabled(editable);
        export.setEnabled(editable && latest != null);
        cancel.setEnabled(worker != null && !cancelRequested);
        computerCounts.setEnabled(editable);
        warmups.setEnabled(editable);
        trials.setEnabled(editable);
        blockChoices.values().forEach(choice -> choice.setEnabled(editable));
    }

    private void chooseImport() {
        var chooser = new JFileChooser(paths.getOutputDirectory().toFile());
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            importBundle(chooser.getSelectedFile().toPath());
        }
    }

    private void chooseExport() {
        var chooser = new JFileChooser(paths.getOutputDirectory().toFile());
        chooser.setSelectedFile(paths.getOutputDirectory().resolve("block-size-sweep").toFile());
        chooser.setDialogTitle("Save a new directory for the CSV bundle");
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            exportBundle(chooser.getSelectedFile().toPath());
        }
    }

    void importBundle(Path directory) {
        useBundle("Reading CSV bundle...", "CSV bundle imported.",
                () -> new CompletedSweep(CudaBlockSweepCsv.readBundle(directory)));
    }

    void exportBundle(Path directory) {
        if (latest == null) {
            return;
        }
        var snapshot = latest.result();
        useBundle("Writing CSV bundle...", "CSV bundle exported.", () -> {
            CudaBlockSweepCsv.writeBundle(directory, snapshot);
            return null;
        });
    }

    private void useBundle(String working, String success, Callable<CompletedSweep> operation) {
        if (worker != null || fileWorker != null) {
            return;
        }
        errorView.setVisible(false);
        status.setText(working);
        fileWorker = new SwingWorker<>() {
            @Override protected CompletedSweep doInBackground() throws Exception {
                return operation.call();
            }

            @Override protected void done() {
                try {
                    var result = get();
                    if (result != null) {
                        showResult(result);
                    }
                    status.setText(success);
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    showFailure("CSV operation interrupted.", failure);
                } catch (ExecutionException failure) {
                    showFailure("CSV operation failed.", failure.getCause());
                } finally {
                    fileWorker = null;
                    setAvailable(true);
                    busy.accept(false);
                }
            }
        };
        setAvailable(false);
        busy.accept(true);
        fileWorker.execute();
    }

    private void showFailure(String context, Throwable failure) {
        status.setText(context + " " + CudaFailureFeedback.summary(failure));
        errors.setText(CudaFailureFeedback.detail(failure));
        errors.setCaretPosition(0);
        errorView.setVisible(true);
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
        if (!DesktopFullscreen.changing(this)) cancel();
        super.removeNotify();
    }

    private CudaBlockSweepConfig configuration() {
        IntegerInputs.commit(warmups, "Warm-up count");
        IntegerInputs.commit(trials, "Measured trial count");
        return new CudaBlockSweepConfig(selectedComputerCounts(), selectedBlockSizes(),
                (int) warmups.getValue(), (int) trials.getValue());
    }

    private void addSpinner(JSpinner spinner, String caption) {
        IntegerInputs.preserveUncommittedText(spinner);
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
        return IntegerInputs.parseSelections(computerCounts.getText());
    }
}
