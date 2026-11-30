package cybershield;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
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

    private final JButton resetButton =
            new JButton("Reset");

    private final JLabel summaryLabel =
            new JLabel("No network initialized.");

    private final JLabel statusLabel =
            new JLabel("Choose a configuration, then initialize the network.");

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

    private Network network;
    private boolean busy;

    public CyberShieldGUI() {
        super("CyberShield - Network Attack Containment Simulator");

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(900, 620);
        setMinimumSize(new java.awt.Dimension(700, 450));
        setLocationRelativeTo(null);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        setContentPane(root);

        JPanel heading = new JPanel(new GridLayout(0, 1, 0, 5));

        JLabel title = new JLabel("CyberShield");
        title.setFont(title.getFont().deriveFont(
                java.awt.Font.BOLD, 26f));

        heading.add(title);
        heading.add(new JLabel("Network Attack Containment Simulator"));
        heading.add(new JLabel(
                "Muhammad Hamza Naseer - 247121"
                + "    |    Sultan Majeed - 247187"));

        JPanel configuration = new JPanel(new FlowLayout(
                FlowLayout.LEFT, 10, 8));

        configuration.add(new JLabel("Topology:"));
        configuration.add(topologyBox);
        configuration.add(new JLabel("Computers:"));
        configuration.add(sizeSpinner);
        configuration.add(new JLabel("Defence:"));
        configuration.add(defenceBox);
        configuration.add(initializeButton);
        configuration.add(resetButton);

        JPanel top = new JPanel(new BorderLayout(0, 12));
        top.add(heading, BorderLayout.NORTH);
        top.add(configuration, BorderLayout.CENTER);

        root.add(top, BorderLayout.NORTH);

        JTable table = new JTable(tableModel);
        table.setRowHeight(26);
        table.setFillsViewportHeight(true);
        table.getTableHeader().setReorderingAllowed(false);

        JScrollPane scrollPane = new JScrollPane(table);
        scrollPane.setBorder(
                BorderFactory.createTitledBorder("Computer states"));

        root.add(scrollPane, BorderLayout.CENTER);

        JPanel footer = new JPanel(new GridLayout(0, 1, 0, 6));
        footer.add(summaryLabel);
        footer.add(statusLabel);

        root.add(footer, BorderLayout.SOUTH);

        initializeButton.addActionListener(event -> initializeNetwork());
        resetButton.addActionListener(event -> resetNetwork());

        resetButton.setEnabled(false);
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

    private void setBusy(boolean value) {
        busy = value;

        topologyBox.setEnabled(!value);
        defenceBox.setEnabled(!value);
        sizeSpinner.setEnabled(!value);
        initializeButton.setEnabled(!value);
        resetButton.setEnabled(!value && network != null);
    }

    private void initializeNetwork() {
        if (busy) {
            return;
        }

        try {
            // Commit typed spinner text before reading its value.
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

        setBusy(true);
        statusLabel.setText("Initializing network...");

        // Build away from Swing's event thread.
        new SwingWorker<Network, Void>() {
            @Override
            protected Network doInBackground() {
                return createNetwork(topology, size, scenario);
            }

            @Override
            protected void done() {
                try {
                    network = get();
                    displayNetwork();

                    String defenceDescription = "No defence";

                    if (scenario == NetworkFactory.ISOLATION) {
                        defenceDescription = "Computer 1 isolated";
                    } else if (scenario == NetworkFactory.PROTECTION) {
                        defenceDescription =
                                "Computer " + (size / 2 + 1) + " protected";
                    }

                    statusLabel.setText(
                            "Initialized: " + topology + " | "
                            + defenceDescription + " | Step 0");
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    statusLabel.setText("Initialization interrupted.");
                } catch (java.util.concurrent.ExecutionException exception) {
                    statusLabel.setText("Initialization failed.");

                    JOptionPane.showMessageDialog(
                            CyberShieldGUI.this,
                            String.valueOf(exception.getCause()),
                            "Initialization error",
                            JOptionPane.ERROR_MESSAGE);
                } finally {
                    setBusy(false);
                }
            }
        }.execute();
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

        summaryLabel.setText(
                "Computers: " + network.getSize()
                + "    |    Compromised: " + compromised
                + "    |    Healthy: " + (network.getSize() - compromised));
    }

    private void resetNetwork() {
        if (busy) {
            return;
        }

        network = null;
        tableModel.setRowCount(0);
        summaryLabel.setText("No network initialized.");
        statusLabel.setText(
                "Choose a configuration, then initialize the network.");
        resetButton.setEnabled(false);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            CyberShieldGUI window = new CyberShieldGUI();
            window.setVisible(true);
        });
    }
}