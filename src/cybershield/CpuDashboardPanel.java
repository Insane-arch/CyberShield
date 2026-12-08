package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JComboBox;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.JTextField;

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
    private final JTabbedPane views = new JTabbedPane();
    private final JLabel status = new JLabel("CPU execution workspace");

    CpuDashboardPanel() {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        getAccessibleContext().setAccessibleName("CPU parallelism workspace");
        addLabeled(controls, "Execution mode", mode);
        addLabeled(controls, "Simulation workers", workers);
        addLabeled(controls, "Benchmark worker counts", benchmarkWorkers);
        benchmarkWorkers.setToolTipText("Enter distinct worker counts separated by commas.");
        mode.addActionListener(event -> updateWorkers());
        updateWorkers();
        addLabeled(workloadControls, "Topology", topology);
        addLabeled(workloadControls, "Computers", computers);
        addLabeled(workloadControls, "Simulation steps", steps);
        addLabeled(workloadControls, "Defence", defence);
        for (var input : java.util.List.of(computers, steps, workers)) {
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
        var header = new JPanel(new GridLayout(0, 1));
        header.add(workloadControls);
        header.add(controls);
        add(header, BorderLayout.NORTH);
        add(views, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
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
        workers.setEnabled(mode.getSelectedItem() != CpuExecutionResult.Mode.SEQUENTIAL);
    }

    private static void addLabeled(JPanel panel, String caption, javax.swing.JComponent control) {
        var label = new JLabel(caption);
        label.setLabelFor(control);
        panel.add(label);
        panel.add(control);
    }
}
