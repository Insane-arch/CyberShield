package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import javax.swing.JTextField;

final class CudaBlockSweepPanel extends JPanel {
    private final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final JTextField computerCounts = new JTextField("129", 13);
    private final JPanel blockControls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final Map<Integer, JCheckBox> blockChoices = new LinkedHashMap<>();
    private final JSpinner warmups = new JSpinner(new SpinnerNumberModel(1, 0, CudaBenchmarkConfig.MAX_WARMUPS, 1));
    private final JSpinner trials = new JSpinner(new SpinnerNumberModel(3, 1, CudaBenchmarkConfig.MAX_TRIALS, 1));
    private final JButton run = new JButton("Check sweep settings");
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
        addSpinner(warmups, "Sweep warm-ups");
        addSpinner(trials, "Sweep measured trials");
        controls.add(run);
        run.addActionListener(event -> preview());
        blockControls.add(new JLabel("Threads per block"));
        for (int size : CudaSimulationConfig.SUPPORTED_BLOCK_SIZES) {
            var choice = new JCheckBox(Integer.toString(size), true);
            blockChoices.put(size, choice);
            blockControls.add(choice);
        }
        var header = new JPanel(new GridLayout(0, 1));
        header.add(controls);
        header.add(blockControls);
        add(header, BorderLayout.NORTH);
        add(status, BorderLayout.SOUTH);
    }

    private void preview() {
        try {
            var config = configuration();
            var plan = new CudaBlockSweepPlan(config.workloads(), config.warmups(), config.trials());
            status.setText(plan.workloads().size() + " configurations · " + plan.totalExecutions() + " native runs");
        } catch (IllegalArgumentException failure) {
            status.setText(failure.getMessage());
        }
    }

    private CudaBlockSweepConfig configuration() {
        CudaIntegerInput.commit(warmups, "Warm-up count");
        CudaIntegerInput.commit(trials, "Measured trial count");
        return new CudaBlockSweepConfig(selectedComputerCounts(), selectedBlockSizes(),
                (int) warmups.getValue(), (int) trials.getValue());
    }

    private void addSpinner(JSpinner spinner, String caption) {
        CudaIntegerInput.preserveUncommittedText(spinner);
        var label = new JLabel(caption);
        label.setLabelFor(spinner);
        controls.add(label);
        controls.add(spinner);
    }

    List<Integer> selectedBlockSizes() {
        return blockChoices.entrySet().stream().filter(entry -> entry.getValue().isSelected())
                .map(Map.Entry::getKey).toList();
    }

    List<Integer> selectedComputerCounts() {
        return CudaBlockSweepConfig.parseSelections(computerCounts.getText());
    }
}
