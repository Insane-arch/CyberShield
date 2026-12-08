package cybershield;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;

final class DistributedDashboardPanel extends JPanel {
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
        add(status, BorderLayout.SOUTH);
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
