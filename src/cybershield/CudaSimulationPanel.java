package cybershield;

import java.awt.BorderLayout;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

final class CudaSimulationPanel extends JPanel {
    private final JTabbedPane views = new JTabbedPane();

    CudaSimulationPanel(ProjectPaths paths) {
        super(new BorderLayout());
        views.addTab("GPU information", new CudaDeviceInfoPanel(paths));
        add(views, BorderLayout.CENTER);
    }
}
