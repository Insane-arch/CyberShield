package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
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
    private final JTabbedPane views = new JTabbedPane();

    CudaSimulationPanel(ProjectPaths paths) {
        super(new BorderLayout());
        JLabel computerLabel = new JLabel("Computers");
        computerLabel.setLabelFor(computers);
        controls.add(computerLabel);
        controls.add(computers);
        add(controls, BorderLayout.NORTH);
        views.addTab("GPU information", new CudaDeviceInfoPanel(paths));
        add(views, BorderLayout.CENTER);
    }
}
