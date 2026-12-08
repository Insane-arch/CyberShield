package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.text.ParseException;
import javax.swing.JButton;
import java.util.Locale;
import javax.swing.JComboBox;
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
    private final JComboBox<Integer> blockSize = new JComboBox<>(
            CudaSimulationConfig.SUPPORTED_BLOCK_SIZES.toArray(Integer[]::new));
    private final JLabel geometry = new JLabel();

    private final JButton run = new JButton("Run CUDA");
    private final JButton cancel = new JButton("Cancel");
    private final JLabel status = new JLabel("Ready");
    private final CudaExecutionController controller;

    private final JTabbedPane views = new JTabbedPane();

    private void updateSteps() {
        boolean automatic = automaticSteps.isSelected();
        if (automatic) {
            steps.setValue(CudaSimulationConfig.recommendedSteps((int) computers.getValue()));
        }
        steps.setEnabled(automaticSteps.isEnabled() && !automatic);
    }
    private CudaSimulationConfig configuration() {
        return new CudaSimulationConfig((int) computers.getValue(), (int) steps.getValue(),
                (int) blockSize.getSelectedItem());
    }

    private void updateGeometry() {
        var config = configuration();
        geometry.setText(String.format(Locale.ROOT, "%d blocks, %d unused threads",
                config.gpuBlocks(), config.unusedThreads()));
    }

    CudaSimulationPanel(ProjectPaths paths) {
        super(new BorderLayout());
        controller = new CudaExecutionController(new CudaSimulationService(paths));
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
        blockSize.setSelectedItem(CudaSimulationConfig.DEFAULT_BLOCK_SIZE);
        JLabel blockLabel = new JLabel("Threads per block");
        blockLabel.setLabelFor(blockSize);
        controls.add(blockLabel);
        controls.add(blockSize);
        controls.add(geometry);
        computers.addChangeListener(event -> updateGeometry());
        blockSize.addActionListener(event -> updateGeometry());
        updateGeometry();
        controls.add(run);
        controls.add(cancel);
        run.addActionListener(event -> runSimulation());
        cancel.addActionListener(event -> cancelSimulation());
        updateControls(true);
        add(controls, BorderLayout.NORTH);
        views.addTab("GPU information", new CudaDeviceInfoPanel(paths));
        add(views, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    private void runSimulation() {
        try {
            computers.commitEdit();
            if (!automaticSteps.isSelected()) {
                steps.commitEdit();
            }
            var config = configuration();
            controller.start(config, (result, failure) -> {
                status.setText(switch (controller.state()) {
                    case SUCCEEDED -> "CPU/GPU verification passed.";
                    case CANCELLED -> "CUDA simulation cancelled.";
                    default -> "CUDA simulation failed. " + failure.getMessage();
                });
                updateControls(true);
            });
            updateControls(false);
            status.setText("Running CUDA simulation...");
        } catch (ParseException | IllegalArgumentException failure) {
            status.setText("Enter valid computer and step counts.");
        }
    }

    private void cancelSimulation() {
        if (controller.cancel()) {
            cancel.setEnabled(false);
            status.setText("Cancelling CUDA simulation...");
        }
    }

    private void updateControls(boolean ready) {
        computers.setEnabled(ready);
        automaticSteps.setEnabled(ready);
        steps.setEnabled(ready && !automaticSteps.isSelected());
        blockSize.setEnabled(ready);
        run.setEnabled(ready);
        cancel.setEnabled(!ready);
    }

    @Override
    public void removeNotify() {
        cancelSimulation();
        super.removeNotify();
    }
}
