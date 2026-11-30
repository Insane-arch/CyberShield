package cybershield;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187
//
// GUI implementation: Muhammad Hamza Naseer

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

public class CyberShieldGUI extends JFrame {
    private final JComboBox<String> topologyBox =
            new JComboBox<>(new String[]{"Chain", "Ring", "Star"});

    private final JComboBox<String> defenceBox =
            new JComboBox<>(new String[]{
                "No defence", "Isolate source", "Protect middle"
            });

    private final JSpinner sizeSpinner =
            new JSpinner(new SpinnerNumberModel(7, 3, 1000, 1));

    private final JButton initializeButton =
            new JButton("Initialize network");
    private final JButton stepButton = new JButton("Next step");
    private final JButton runButton = new JButton("Run");
    private final JButton pauseButton = new JButton("Pause");
    private final JButton resetButton = new JButton("Reset");

    private final JLabel summaryLabel =
            new JLabel("No network initialized.");
    private final JLabel statusLabel =
            new JLabel("Choose a configuration, then initialize the network.");

    private final NetworkDiagramPanel diagramPanel =
            new NetworkDiagramPanel();

    private final DefaultTableModel tableModel =
            new DefaultTableModel(
                    new Object[]{
                        "Computer", "State", "Isolated", "Protected"
                    }, 0) {
                @Override
                public boolean isCellEditable(int row, int column) {
                    return false;
                }
            };

    private final Timer runTimer;

    private Network network;
    private SequentialSimulator simulator;
    private boolean busy;
    private boolean running;
    private boolean pauseRequested;
    private boolean stable;
    private int currentStep;
    private String activeDescription = "";
    private String activeTopology = "";

    public CyberShieldGUI() {
        super("CyberShield - Network Attack Containment Simulator");

        // A queued timer event must not start a step after Pause.
        runTimer = new Timer(400, event -> {
            if (running) {
                advanceStep();
            }
        });
        runTimer.setRepeats(false);

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1280, 820);
        setMinimumSize(new Dimension(950, 600));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        setContentPane(root);

        JPanel heading = new JPanel(new GridLayout(0, 1, 0, 5));

        JLabel title = new JLabel("CyberShield");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 26f));

        heading.add(title);
        heading.add(new JLabel("Network Attack Containment Simulator"));
        heading.add(new JLabel(
                "Muhammad Hamza Naseer - 247121"
                + "    |    Sultan Majeed - 247187"));

        JPanel configuration =
                new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 8));

        configuration.add(new JLabel("Topology:"));
        configuration.add(topologyBox);
        configuration.add(new JLabel("Computers:"));
        configuration.add(sizeSpinner);
        configuration.add(new JLabel("Defence:"));
        configuration.add(defenceBox);

        JPanel actions =
                new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));

        actions.add(initializeButton);
        actions.add(stepButton);
        actions.add(runButton);
        actions.add(pauseButton);
        actions.add(resetButton);

        JPanel controls = new JPanel(new GridLayout(0, 1));
        controls.add(configuration);
        controls.add(actions);

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.add(heading, BorderLayout.NORTH);
        top.add(controls, BorderLayout.CENTER);
        root.add(top, BorderLayout.NORTH);

        JTable table = new JTable(tableModel);
        table.setRowHeight(26);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);

        JScrollPane tableScroll = new JScrollPane(table);
        tableScroll.setBorder(
                BorderFactory.createTitledBorder("Computer states"));
        tableScroll.setMinimumSize(new Dimension(300, 200));

        JScrollPane diagramScroll = new JScrollPane(diagramPanel);
        diagramScroll.setBorder(
                BorderFactory.createTitledBorder("Network diagram"));
        diagramScroll.setMinimumSize(new Dimension(300, 200));
        diagramScroll.getVerticalScrollBar().setUnitIncrement(20);
        diagramScroll.getHorizontalScrollBar().setUnitIncrement(20);

        JSplitPane splitPane = new JSplitPane(
                JSplitPane.HORIZONTAL_SPLIT,
                tableScroll,
                diagramScroll);

        splitPane.setResizeWeight(0.36);
        splitPane.setDividerLocation(420);
        splitPane.setContinuousLayout(true);
        root.add(splitPane, BorderLayout.CENTER);

        JPanel footer = new JPanel(new GridLayout(0, 1, 0, 6));
        footer.add(summaryLabel);
        footer.add(statusLabel);
        root.add(footer, BorderLayout.SOUTH);

        initializeButton.addActionListener(event -> initializeNetwork());

        stepButton.addActionListener(event -> {
            if (!running) {
                advanceStep();
            }
        });

        runButton.addActionListener(event -> startRunning());
        pauseButton.addActionListener(event -> pauseRunning());
        resetButton.addActionListener(event -> resetNetwork());

        refreshControls();
    }

    private void refreshControls() {
        boolean idle = !busy && !running;

        topologyBox.setEnabled(idle);
        defenceBox.setEnabled(idle);
        sizeSpinner.setEnabled(idle);
        initializeButton.setEnabled(idle);

        stepButton.setEnabled(idle && simulator != null && !stable);
        runButton.setEnabled(idle && simulator != null && !stable);
        pauseButton.setEnabled(running);
        resetButton.setEnabled(idle && network != null);
    }

    private Network createNetwork(
            String topology, int size, int scenario) {

        switch (topology) {
            case "Chain":
                return NetworkFactory.createChainScenario(size, scenario);
            case "Ring":
                return NetworkFactory.createRingScenario(size, scenario);
            case "Star":
                return NetworkFactory.createStarScenario(size, scenario);
            default:
                throw new IllegalArgumentException("Unknown topology.");
        }
    }

    private void initializeNetwork() {
        if (busy || running) {
            return;
        }

        try {
            sizeSpinner.commitEdit();
        } catch (java.text.ParseException exception) {
            JOptionPane.showMessageDialog(
                    this,
                    "Enter a whole number from 3 to 1000.",
                    "Invalid computer count",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        int size = ((Number) sizeSpinner.getValue()).intValue();

        if (size < 3 || size > 1000) {
            JOptionPane.showMessageDialog(
                    this,
                    "Computer count must be between 3 and 1000.",
                    "Invalid computer count",
                    JOptionPane.WARNING_MESSAGE);
            return;
        }

        String topology = (String) topologyBox.getSelectedItem();

        int scenario;
        switch (defenceBox.getSelectedIndex()) {
            case 1:
                scenario = NetworkFactory.ISOLATION;
                break;
            case 2:
                scenario = NetworkFactory.PROTECTION;
                break;
            default:
                scenario = NetworkFactory.NO_DEFENCE;
        }

        runTimer.stop();
        busy = true;
        refreshControls();
        statusLabel.setText("Initializing network...");

        new SwingWorker<Network, Void>() {
            @Override
            protected Network doInBackground() {
                return createNetwork(topology, size, scenario);
            }

            @Override
            protected void done() {
                try {
                    network = get();
                    simulator = new SequentialSimulator(network);
                    currentStep = 0;
                    stable = false;
                    pauseRequested = false;
                    activeTopology = topology;

                    String defence = "No defence";

                    if (scenario == NetworkFactory.ISOLATION) {
                        defence = "Computer 1 isolated";
                    } else if (scenario == NetworkFactory.PROTECTION) {
                        defence = "Computer " + (size / 2 + 1) + " protected";
                    }

                    activeDescription = topology + " | " + defence;
                    displayNetwork();

                    statusLabel.setText(
                            activeDescription + " | Step 0 | Ready");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("Initialization interrupted.");
                } catch (ExecutionException exception) {
                    statusLabel.setText("Initialization failed.");
                    showError("Initialization error", exception.getCause());
                } finally {
                    busy = false;
                    refreshControls();
                }
            }
        }.execute();
    }

    private void startRunning() {
        if (busy || running || simulator == null || stable) {
            return;
        }

        running = true;
        pauseRequested = false;
        refreshControls();
        advanceStep();
    }

    private void pauseRunning() {
        if (!running) {
            return;
        }

        running = false;
        runTimer.stop();
        pauseRequested = busy;

        statusLabel.setText(
                activeDescription
                + " | Step " + currentStep
                + (busy
                        ? " | Pausing after current step..."
                        : " | Paused"));

        refreshControls();
    }

    private void advanceStep() {
        if (busy || simulator == null || stable) {
            return;
        }

        final SequentialSimulator activeSimulator = simulator;

        busy = true;
        refreshControls();

        statusLabel.setText(
                activeDescription
                + " | Computing step " + (currentStep + 1));

        new SwingWorker<Integer, Void>() {
            @Override
            protected Integer doInBackground() {
                return activeSimulator.runStep();
            }

            @Override
            protected void done() {
                try {
                    int newlyCompromised = get();

                    currentStep++;
                    stable = newlyCompromised == 0;
                    displayNetwork();

                    if (stable) {
                        running = false;
                        runTimer.stop();
                    }

                    String state;

                    if (stable) {
                        state = "Stopped: no further spread";
                    } else if (pauseRequested) {
                        state = "Paused";
                    } else if (running) {
                        state = "Running";
                    } else {
                        state = "Ready";
                    }

                    statusLabel.setText(
                            activeDescription
                            + " | Step " + currentStep
                            + " | Newly compromised: " + newlyCompromised
                            + " | " + state);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    failStep(
                            "Step interrupted. Initialize a fresh network.");
                } catch (ExecutionException exception) {
                    failStep(
                            "Step failed. Initialize a fresh network.");
                    showError("Simulation error", exception.getCause());
                } finally {
                    busy = false;
                    pauseRequested = false;
                    refreshControls();

                    if (running && simulator != null && !stable) {
                        runTimer.restart();
                    }
                }
            }
        }.execute();
    }

    private void failStep(String message) {
        running = false;
        runTimer.stop();
        simulator = null;
        statusLabel.setText(message);
    }

    private void showError(String title, Throwable failure) {
        JOptionPane.showMessageDialog(
                this,
                String.valueOf(failure),
                title,
                JOptionPane.ERROR_MESSAGE);
    }

    private void displayNetwork() {
        tableModel.setRowCount(0);
        int compromised = 0;

        for (int id = 1; id <= network.getSize(); id++) {
            ComputerNode computer = network.getComputer(id);

            if (computer.isCompromised()) {
                compromised++;
            }

            tableModel.addRow(new Object[]{
                computer.getId(),
                computer.isCompromised() ? "COMPROMISED" : "HEALTHY",
                computer.isIsolated() ? "Yes" : "No",
                computer.isProtected() ? "Yes" : "No"
            });
        }

        // Called on the event thread after background work completes.
        // The diagram copies this completed state for later repaints.
        diagramPanel.showNetwork(network, activeTopology);

        summaryLabel.setText(
                "Computers: " + network.getSize()
                + "    |    Compromised: " + compromised
                + "    |    Healthy: "
                + (network.getSize() - compromised));
    }

    private void resetNetwork() {
        if (busy || running) {
            return;
        }

        runTimer.stop();
        network = null;
        simulator = null;
        currentStep = 0;
        stable = false;
        pauseRequested = false;
        activeDescription = "";
        activeTopology = "";

        tableModel.setRowCount(0);
        diagramPanel.clearNetwork();

        summaryLabel.setText("No network initialized.");
        statusLabel.setText(
                "Choose a configuration, then initialize the network.");

        refreshControls();
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            CyberShieldGUI window = new CyberShieldGUI();
            window.setVisible(true);
        });
    }
}