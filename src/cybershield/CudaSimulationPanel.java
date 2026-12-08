package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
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
    private final JTabbedPane views = new JTabbedPane();

    private void updateSteps() {
        boolean automatic = automaticSteps.isSelected();
        if (automatic) {
            steps.setValue(CudaSimulationConfig.recommendedSteps((int) computers.getValue()));
        }
        steps.setEnabled(!automatic);
    }
    CudaSimulationPanel(ProjectPaths paths) {
        super(new BorderLayout());
        JLabel computerLabel = new JLabel("Computers");
        computerLabel.setLabelFor(computers);
        controls.add(computerLabel);
        controls.add(computers);
        JLabel stepLabel = new JLabel("Steps");
        stepLabel.setLabelFor(steps);
        controls.add(stepLabel);
        controls.add(steps);
        controls.add(automaticSteps);
        automaticSteps.addActionListener(event -> updateSteps());
        computers.addChangeListener(event -> updateSteps());
        updateSteps();
        add(controls, BorderLayout.NORTH);
        views.addTab("GPU information", new CudaDeviceInfoPanel(paths));
        add(views, BorderLayout.CENTER);
    }
}
