package cybershield;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import javax.swing.SpinnerNumberModel;
import javax.swing.table.DefaultTableModel;

final class DistributedDashboardPanel extends JPanel {

    private final JButton run =
            new JButton("Run distributed comparison");

    private final JButton runMpi =
            new JButton("Run local MPI batch");

    private final JButton runCluster =
            new JButton("Run physical MPI batch");

    private final JButton cancel =
            new JButton("Cancel run");

    private final JSpinner ranks = new JSpinner(
            new SpinnerNumberModel(
                    3,
                    MpjConfiguration.MIN_RANKS,
                    MpjConfiguration.MAX_RANKS,
                    1));

    private final JLabel timing =
            new JLabel("Timing appears after a verified run.");

    private final DistributedPerformancePanel performance =
            new DistributedPerformancePanel();

    private final JTabbedPane results = new JTabbedPane();

    private final DefaultTableModel workerRows =
            resultModel("Worker endpoint");

    private final DefaultTableModel mpiRows =
            resultModel("Rank");

    private final JTextArea output =
            new JTextArea(12, 65);

    private final JPanel configuration =
            new JPanel(new GridBagLayout());

    private final JCheckBox localWorkers = new JCheckBox(
            "Launch three local loopback workers for this run");

    private final JLabel status =
            new JLabel("Workers have not been contacted.");

    private final JTextField classes =
            new JTextField(28);

    private final JTextField machines =
            new JTextField(28);

    private final List<JTextField> hosts =
            new ArrayList<>();

    private final List<JSpinner> ports =
            new ArrayList<>();

    private final JSpinner connectTimeout =
            new JSpinner(new SpinnerNumberModel(
                    5000, 1, 3_600_000, 500));

    private final JSpinner readTimeout =
            new JSpinner(new SpinnerNumberModel(
                    10000, 1, 3_600_000, 500));

    private Thread active;

    private final java.util.function.Consumer<HistoryRecord>
            history;

    DistributedDashboardPanel() {
        this(ignored -> {});
    }

    DistributedDashboardPanel(
            java.util.function.Consumer<HistoryRecord> history) {

        super(new BorderLayout(8, 8));

        this.history = history;

        JLabel classLabel =
                new JLabel("Sultan’s compiled classes");

        classes.getAccessibleContext().setAccessibleName(
                classLabel.getText());

        addField(
                classLabel,
                browser(classes, true),
                0, 0);

        classLabel.setLabelFor(classes);

        classes.setToolTipText(
                "Select the distributed backend out directory.");

        for (int index = 0;
                index < DistributedConfiguration.WORKER_COUNT;
                index++) {

            JTextField host =
                    new JTextField("127.0.0.1", 20);

            JSpinner port = new JSpinner(
                    new SpinnerNumberModel(
                            5001 + index, 1, 65535, 1));

            IntegerInputs.preserveUncommittedText(port);

            hosts.add(host);
            ports.add(port);

            JLabel label =
                    new JLabel("Worker " + (index + 1) + " host");

            label.setLabelFor(host);

            JLabel portLabel = new JLabel("Port");

            portLabel.setLabelFor(port);

            port.getAccessibleContext().setAccessibleName(
                    "Worker " + (index + 1) + " port");

            addField(label, host, index + 1, 0);
            addField(portLabel, port, index + 1, 2);
        }

        for (var input :
                List.of(connectTimeout, readTimeout, ranks)) {

            IntegerInputs.preserveUncommittedText(input);
        }

        addField(
                new JLabel("Connection timeout (ms)"),
                connectTimeout, 4, 0);

        addField(
                new JLabel("Read timeout (ms)"),
                readTimeout, 4, 2);

        GridBagConstraints workerOptions =
                new GridBagConstraints();

        workerOptions.gridy = 5;
        workerOptions.gridwidth = 4;
        workerOptions.anchor =
                GridBagConstraints.LINE_START;

        configuration.add(localWorkers, workerOptions);

        addField(new JLabel("MPI ranks"), ranks, 6, 0);

        JLabel machinesLabel =
                new JLabel("MPI machines file");

        machines.getAccessibleContext().setAccessibleName(
                "MPI machines file");

        machines.setToolTipText(
                "Required only for physical MPI cluster execution.");

        addField(
                machinesLabel,
                browser(machines, false),
                7, 0);

        machinesLabel.setLabelFor(machines);

        JLabel clusterHint = new JLabel(
                "Physical MPI requires running daemons and matching backend paths.");

        GridBagConstraints hint =
                new GridBagConstraints();

        hint.gridx = 0;
        hint.gridy = 8;
        hint.gridwidth = 4;
        hint.anchor = GridBagConstraints.LINE_START;
        hint.insets = new Insets(4, 6, 4, 6);

        configuration.add(clusterHint, hint);

        add(configuration, BorderLayout.NORTH);

        status.getAccessibleContext().setAccessibleName(
                "Distributed execution status");

        JPanel actions = new JPanel(
                new java.awt.FlowLayout(
                        java.awt.FlowLayout.LEADING));

        actions.add(run);
        actions.add(runMpi);
        actions.add(runCluster);
        actions.add(cancel);

        runCluster.setToolTipText(
                "Execute the MPI batch using niodev cluster mode.");

        JPanel footer =
                new JPanel(new BorderLayout());

        footer.add(actions, BorderLayout.NORTH);
        footer.add(status, BorderLayout.CENTER);

        timing.setToolTipText(
                "Process time includes startup, verification and "
                + "communication. Separate communication time "
                + "is unavailable.");

        footer.add(timing, BorderLayout.SOUTH);

        add(footer, BorderLayout.SOUTH);

        output.setEditable(false);

        output.getAccessibleContext().setAccessibleName(
                "Coordinator output");

        results.addTab(
                "Run output", new JScrollPane(output));

        results.addTab(
                "Worker results",
                resultTable(workerRows, "Worker results"));

        results.addTab(
                "MPI results",
                resultTable(mpiRows, "MPI rank results"));

        results.addTab("Performance", performance);

        add(results, BorderLayout.CENTER);

        cancel.setEnabled(false);

        run.addActionListener(event -> start(false, false));

        runMpi.addActionListener(event -> start(true, false));

        runCluster.addActionListener(event -> start(true, true));

        cancel.addActionListener(event -> cancelRun());
    }

    private JPanel browser(
            JTextField field, boolean directory) {

        JPanel panel = new JPanel(new BorderLayout(5, 0));

        JButton browse = new JButton("Browse");

        browse.setToolTipText(directory
                ? "Select compiled backend directory"
                : "Select MPI machines file");

        browse.addActionListener(event -> {

            JFileChooser chooser = new JFileChooser();

            chooser.setFileSelectionMode(directory
                    ? JFileChooser.DIRECTORIES_ONLY
                    : JFileChooser.FILES_ONLY);

            if (!field.getText().isBlank()) {
                try {
                    chooser.setSelectedFile(
                            Path.of(field.getText().strip()).toFile());
                } catch (IllegalArgumentException ignored) {
                    // Open the default browser location.
                }
            }

            if (chooser.showOpenDialog(this)
                    == JFileChooser.APPROVE_OPTION) {

                field.setText(
                        chooser.getSelectedFile().getAbsolutePath());
            }
        });

        panel.add(field, BorderLayout.CENTER);
        panel.add(browse, BorderLayout.EAST);

        return panel;
    }

    private void cancelRun() {

        if (active != null) {

            cancel.setEnabled(false);

            status.setText("Cancelling distributed run…");

            active.interrupt();
        }
    }

    @Override
    public void removeNotify() {
        cancelRun();
        super.removeNotify();
    }

    private void start(boolean mpi, boolean cluster) {

        final DistributedConfiguration selected;
        final MpjConfiguration mpiConfig;

        try {

            selected = mpi
                    ? null
                    : selectedConfiguration();

            mpiConfig = mpi
                    ? (cluster
                        ? selectedClusterConfiguration()
                        : selectedMpiConfiguration())
                    : null;

        } catch (IllegalArgumentException failure) {

            status.setText(failure.getMessage());
            return;
        }

        boolean manageWorkers = localWorkers.isSelected();

        (mpi ? mpiRows : workerRows).setRowCount(0);

        results.setSelectedIndex(0);

        performance.clear();

        output.setText("");

        timing.setText("Measuring…");

        status.setText(cluster
                ? "Launching physical MPI cluster…"
                : mpi
                    ? "Launching local MPI ranks…"
                    : "Contacting the configured workers…");

        run.setEnabled(false);
        runMpi.setEnabled(false);
        runCluster.setEnabled(false);
        cancel.setEnabled(true);

        cancel.setToolTipText(cluster
                ? "Cancels the launcher; remote ranks may require manual cleanup."
                : "Cancel the active execution.");

        String mode = cluster
                ? "MPI cluster"
                : mpi ? "MPI" : "Coordinator";

        active = Thread.ofPlatform()
                .daemon(false)
                .name("CyberShield-distributed")
                .start(() -> {

            String message;
            String diagnostics = "";

            DistributedComparison comparison = null;

            try {

                java.util.function.Consumer<String> stream =
                        chunk -> SwingUtilities.invokeLater(
                                () -> output.append(chunk));

                if (mpi) {

                    var result =
                            new MpjExecutionService()
                                    .execute(mpiConfig, stream);

                    comparison =
                            DistributedComparison.verify(result);

                    message = result.tasks().size()
                            + " tasks verified across "
                            + mpiConfig.ranks()
                            + (cluster
                                ? " cluster ranks."
                                : " local ranks.");

                } else {

                    var coordinator =
                            new DistributedCoordinatorService();

                    DistributedResult result =
                            manageWorkers
                            ? coordinator.executeWithLoopbackWorkers(
                                    selected, stream)
                            : coordinator.execute(selected, stream);

                    comparison =
                            DistributedComparison.verify(result);

                    message = result.tasks().size()
                            + " worker results match the local reference.";
                }

            } catch (InterruptedException
                    | java.util.concurrent.CancellationException failure) {

                message = mode + " run cancelled.";

                if (cluster) {
                    diagnostics =
                            "Remote ranks may require manual cleanup.";
                }

                Thread.currentThread().interrupt();

            } catch (
                    NativeProcessExecutor.NativeProcessException failure) {

                message = mode + " exited with code "
                        + failure.getExitCode()
                        + ". See the run output.";

                diagnostics = failure.getStandardError();

            } catch (
                    java.io.IOException
                    | IllegalArgumentException failure) {

                message = mode
                        + " run failed. See the run output.";

                diagnostics = failure.getMessage();

            } catch (RuntimeException failure) {

                message = mode + " encountered an unexpected error.";

                diagnostics = failure.toString();
            }

            DistributedComparison verified = comparison;

            String details = diagnostics;
            String completion = message;

            SwingUtilities.invokeLater(() -> {

                try {

                    if (details != null && !details.isBlank()) {

                        output.append(
                                System.lineSeparator() + details);
                    }

                    status.setText(completion);

                    if (verified != null) {

                        populate(
                                mpi ? mpiRows : workerRows,
                                verified.result());

                        history.accept(
                                ExternalHistoryCapture.distributed(
                                        verified,
                                        selected,
                                        mpiConfig,
                                        manageWorkers));

                        results.setSelectedIndex(mpi ? 2 : 1);

                        performance.showComparison(mode, verified);
                    }

                    if (verified == null) {

                        timing.setText(
                                "Timing requires a verified run.");

                    } else {

                        String speedup =
                                verified.speedup().isPresent()
                                ? String.format(
                                        java.util.Locale.ROOT,
                                        "%.3f×",
                                        verified.speedup().getAsDouble())
                                : "Unavailable";

                        timing.setText(String.format(
                                java.util.Locale.ROOT,
                                "Local computation %.3f ms   |   "
                                + "%s process %.3f ms   |   "
                                + "Speedup incl. launch %s",
                                verified.localCompute().toNanos()
                                        / 1_000_000.0,
                                mode,
                                verified.result().elapsed().toNanos()
                                        / 1_000_000.0,
                                speedup));
                    }

                } finally {

                    active = null;

                    run.setEnabled(true);
                    runMpi.setEnabled(true);
                    runCluster.setEnabled(true);
                    cancel.setEnabled(false);
                }
            });
        });
    }

    private static DefaultTableModel resultModel(
            String executor) {

        return new DefaultTableModel(
                new String[]{
                    "Task", executor, "Defence",
                    "Local count", "Remote count", "Match"
                }, 0) {

            @Override
            public boolean isCellEditable(
                    int row, int column) {
                return false;
            }

            @Override
            public Class<?> getColumnClass(int column) {

                return switch (column) {
                    case 0, 3, 4 -> Integer.class;
                    case 5 -> Boolean.class;
                    default -> String.class;
                };
            }
        };
    }

    private static JScrollPane resultTable(
            DefaultTableModel model, String name) {

        JTable table = new JTable(model);

        table.getAccessibleContext().setAccessibleName(name);

        table.setAutoCreateRowSorter(true);

        table.getColumnModel()
                .getColumn(1)
                .setPreferredWidth(175);

        return new JScrollPane(table);
    }

    private static void populate(
            DefaultTableModel model,
            DistributedResult result) {

        model.setRowCount(0);

        for (var row : result.tasks()) {

            model.addRow(new Object[]{
                row.id(),
                row.executor(),
                row.defence().toString(),
                row.local(),
                row.remote(),
                row.matches()
            });
        }
    }

    private void addField(
            JLabel label,
            java.awt.Component control,
            int row,
            int column) {

        label.setLabelFor(control);

        GridBagConstraints cells =
                new GridBagConstraints();

        cells.gridy = row;
        cells.gridx = column;

        cells.anchor =
                GridBagConstraints.LINE_START;

        cells.insets = new Insets(4, 6, 4, 6);

        configuration.add(label, cells);

        cells.gridx++;

        cells.fill =
                GridBagConstraints.HORIZONTAL;

        cells.weightx = column == 0 ? 1 : 0;

        configuration.add(control, cells);
    }

    boolean managesLocalWorkers() {
        return localWorkers.isSelected();
    }

    MpjConfiguration selectedMpiConfiguration() {

        return new MpjConfiguration(
                selectedClasses(),
                number(ranks),
                MpjConfiguration.DEFAULT_TIMEOUT);
    }

    MpjConfiguration selectedClusterConfiguration() {

        if (machines.getText().isBlank()) {

            throw new IllegalArgumentException(
                    "Select an MPI machines file.");
        }

        return new MpjConfiguration(
                selectedClasses(),
                number(ranks),
                Duration.ofSeconds(90),
                Path.of(machines.getText().strip()));
    }

    private Path selectedClasses() {

        if (classes.getText().isBlank()) {

            throw new IllegalArgumentException(
                    "Enter the collaborator class directory.");
        }

        return Path.of(classes.getText().strip());
    }

    DistributedConfiguration selectedConfiguration() {

        List<DistributedConfiguration.Endpoint> endpoints =
                new ArrayList<>();

        for (int index = 0; index < hosts.size(); index++) {

            endpoints.add(
                    new DistributedConfiguration.Endpoint(
                            hosts.get(index).getText(),
                            number(ports.get(index))));
        }

        if (localWorkers.isSelected()
                && endpoints.stream().anyMatch(
                        endpoint -> !endpoint.host()
                                .equals("127.0.0.1"))) {

            throw new IllegalArgumentException(
                    "Local workers require 127.0.0.1 "
                    + "for all three hosts.");
        }

        return new DistributedConfiguration(
                selectedClasses(),
                endpoints,
                number(connectTimeout),
                number(readTimeout));
    }

    private static int number(JSpinner spinner) {

        try {

            spinner.commitEdit();

            return (Integer) spinner.getValue();

        } catch (java.text.ParseException failure) {

            throw new IllegalArgumentException(
                    "Enter a valid number for each setting.",
                    failure);
        }
    }
}