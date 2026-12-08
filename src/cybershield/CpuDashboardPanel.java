package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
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
        add(controls, BorderLayout.NORTH);
        add(views, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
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
