package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;

final class CudaBlockSweepPanel extends JPanel {
    private final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final JLabel status = new JLabel("Block-size benchmark setup");

    CudaBlockSweepPanel() {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        getAccessibleContext().setAccessibleName("CUDA block-size benchmark workspace");
        add(controls, BorderLayout.NORTH);
        add(status, BorderLayout.SOUTH);
    }
}
