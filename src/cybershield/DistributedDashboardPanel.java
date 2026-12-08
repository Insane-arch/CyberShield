package cybershield;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;

final class DistributedDashboardPanel extends JPanel {
    private final JButton run = new JButton("Run distributed comparison");
    private final JButton cancel = new JButton("Cancel run");
    private final JTextArea output = new JTextArea(12, 65);
    private Thread active;
    private final JPanel configuration = new JPanel(new GridBagLayout());
    private final JCheckBox localWorkers = new JCheckBox("Launch three local loopback workers for this run");
    private final JLabel status = new JLabel("Workers have not been contacted.");
    private final JTextField classes = new JTextField(28);
    private final List<JTextField> hosts = new ArrayList<>();
    private final List<JSpinner> ports = new ArrayList<>();
    private final JSpinner connectTimeout = new JSpinner(new SpinnerNumberModel(5000, 1, 3_600_000, 500));
    private final JSpinner readTimeout = new JSpinner(new SpinnerNumberModel(10000, 1, 3_600_000, 500));

    DistributedDashboardPanel() {
        super(new BorderLayout(8, 8));
        JLabel classLabel = new JLabel("Sultan’s compiled classes");
        classLabel.setLabelFor(classes);
        classes.getAccessibleContext().setAccessibleName(classLabel.getText());
        addField(classLabel, classes, 0, 0);
        for (int index = 0; index < DistributedConfiguration.WORKER_COUNT; index++) {
            JTextField host = new JTextField("127.0.0.1", 20);
            JSpinner port = new JSpinner(new SpinnerNumberModel(5001 + index, 1, 65535, 1));
            hosts.add(host);
            ports.add(port);
            JLabel label = new JLabel("Worker " + (index + 1) + " host");
            label.setLabelFor(host);
            JLabel portLabel = new JLabel("Port");
            portLabel.setLabelFor(port);
            port.getAccessibleContext().setAccessibleName("Worker " + (index + 1) + " port");
            addField(label, host, index + 1, 0);
            addField(portLabel, port, index + 1, 2);
        }
        addField(new JLabel("Connection timeout (ms)"), connectTimeout, 4, 0);
        addField(new JLabel("Read timeout (ms)"), readTimeout, 4, 2);
        GridBagConstraints workerOptions = new GridBagConstraints();
        workerOptions.gridy = 5;
        workerOptions.gridwidth = 4;
        workerOptions.anchor = GridBagConstraints.LINE_START;
        configuration.add(localWorkers, workerOptions);
        add(configuration, BorderLayout.NORTH);
        status.getAccessibleContext().setAccessibleName("Distributed execution status");
        JPanel actions = new JPanel();
        actions.add(run);
        actions.add(cancel);
        actions.add(status);
        add(actions, BorderLayout.SOUTH);
        output.setEditable(false);
        output.getAccessibleContext().setAccessibleName("Coordinator output");
        add(new JScrollPane(output), BorderLayout.CENTER);
        cancel.setEnabled(false);
        run.addActionListener(event -> start());
        cancel.addActionListener(event -> {
            if (active != null) {
                cancel.setEnabled(false);
                status.setText("Cancelling distributed run…");
                active.interrupt();
            }
        });
    }

    private void start() {
        final DistributedConfiguration selected;
        try {
            selected = selectedConfiguration();
        } catch (IllegalArgumentException failure) {
            status.setText(failure.getMessage());
            return;
        }
        boolean manageWorkers = localWorkers.isSelected();
        output.setText("");
        status.setText("Contacting the configured workers…");
        run.setEnabled(false);
        cancel.setEnabled(true);
        active = Thread.ofVirtual().start(() -> {
            String message;
            String diagnostics = "";
            try {
                var coordinator = new DistributedCoordinatorService();
                java.util.function.Consumer<String> stream = chunk -> SwingUtilities.invokeLater(() -> output.append(chunk));
                DistributedResult result = manageWorkers ? coordinator.executeWithLoopbackWorkers(selected, stream)
                        : coordinator.execute(selected, stream);
                message = result.tasks().size() + " worker results match the local reference.";
            } catch (InterruptedException failure) {
                message = "Distributed run cancelled.";
                Thread.currentThread().interrupt();
            } catch (NativeProcessExecutor.NativeProcessException failure) {
                message = "Coordinator exited with code " + failure.getExitCode() + ". See the run output.";
                diagnostics = failure.getStandardError();
            } catch (java.io.IOException | IllegalArgumentException failure) {
                message = failure.getMessage();
            }
            String details = diagnostics;
            String completion = message;
            SwingUtilities.invokeLater(() -> {
                if (!details.isBlank()) {
                    output.append(System.lineSeparator() + details);
                }
                status.setText(completion);
                active = null;
                run.setEnabled(true);
                cancel.setEnabled(false);
            });
        });
    }

    private void addField(JLabel label, java.awt.Component control, int row, int column) {
        label.setLabelFor(control);
        GridBagConstraints cells = new GridBagConstraints();
        cells.gridy = row;
        cells.gridx = column;
        cells.anchor = GridBagConstraints.LINE_START;
        cells.insets = new Insets(4, 6, 4, 6);
        configuration.add(label, cells);
        cells.gridx++;
        cells.fill = GridBagConstraints.HORIZONTAL;
        cells.weightx = column == 0 ? 1 : 0;
        configuration.add(control, cells);
    }

    DistributedConfiguration selectedConfiguration() {
        if (classes.getText().isBlank()) {
            throw new IllegalArgumentException("Enter the collaborator class directory.");
        }
        List<DistributedConfiguration.Endpoint> endpoints = new ArrayList<>();
        for (int index = 0; index < hosts.size(); index++) {
            endpoints.add(new DistributedConfiguration.Endpoint(hosts.get(index).getText(), number(ports.get(index))));
        }
        if (localWorkers.isSelected() && endpoints.stream().anyMatch(endpoint -> !endpoint.host().equals("127.0.0.1"))) {
            throw new IllegalArgumentException("Local workers require 127.0.0.1 for all three hosts.");
        }
        return new DistributedConfiguration(Path.of(classes.getText().strip()), endpoints,
                number(connectTimeout), number(readTimeout));
    }

    private static int number(JSpinner spinner) {
        try {
            spinner.commitEdit();
            return (Integer) spinner.getValue();
        } catch (java.text.ParseException failure) {
            throw new IllegalArgumentException("Enter a valid number for each port and timeout.", failure);
        }
    }
}
