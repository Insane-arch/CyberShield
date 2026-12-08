package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

final class CudaBlockSweepPanel extends JPanel {
    private final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final JTextField computerCounts = new JTextField("129", 13);
    private final JLabel status = new JLabel("Block-size benchmark setup");

    CudaBlockSweepPanel() {
        super(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        getAccessibleContext().setAccessibleName("CUDA block-size benchmark workspace");
        var label = new JLabel("Chain sizes");
        label.setLabelFor(computerCounts);
        computerCounts.setToolTipText("Enter computer counts separated by commas, for example 129, 1000.");
        controls.add(label);
        controls.add(computerCounts);
        add(controls, BorderLayout.NORTH);
        add(status, BorderLayout.SOUTH);
    }

    List<Integer> selectedComputerCounts() {
        return CudaBlockSweepConfig.parseSelections(computerCounts.getText());
    }
}
