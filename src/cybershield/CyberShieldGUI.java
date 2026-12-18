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
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.concurrent.ExecutionException;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSpinner;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.Timer;
import javax.swing.table.DefaultTableModel;

public class CyberShieldGUI extends JFrame {

    private final JComboBox<String> topologyBox =
            new JComboBox<>(new String[]{
                "Chain", "Ring", "Star"
            });

    private final JComboBox<String> defenceBox =
            new JComboBox<>(new String[]{
                "No defence",
                "Isolate source",
                "Protect middle"
            });

    private final JComboBox<String> modeBox =
            new JComboBox<>(new String[]{
                "Sequential",
                "Pooled Parallel"
            });

    private final JSpinner sizeSpinner =
            new JSpinner(new SpinnerNumberModel(
                    7, 3, 1000, 1));

    private final JSpinner workerSpinner =
            new JSpinner(new SpinnerNumberModel(
                    3, 1, 32, 1));

    private final JButton initializeButton =
            new JButton("Initialize network");

    private final JButton stepButton =
            new JButton("Next step");

    private final JButton runButton =
            new JButton("Run");

    private final JButton pauseButton =
            new JButton("Pause");

    private final JButton resetButton =
            new JButton("Reset");

    private final JLabel summaryLabel =
            new JLabel("No network initialized.");

    private final JLabel statusLabel =
            new JLabel(
                    "Choose settings, then initialize the network.");

    private final NetworkDiagramPanel diagramPanel =
            new NetworkDiagramPanel();

    private final DefaultTableModel tableModel =
            new DefaultTableModel(
                    new Object[]{
                        "Computer",
                        "State",
                        "Isolated",
                        "Protected"
                    }, 0) {

                @Override
                public boolean isCellEditable(
                        int row, int column) {
                    return false;
                }
            };

    private final Timer runTimer;

    private SimulationSession session;

    private boolean busy;
    private boolean running;
    private boolean pauseRequested;
    private boolean stable;
    private boolean failed;
    private boolean closing;

    private int currentStep;

    private String activeDescription = "";

    private static final class SimulationSession
            implements AutoCloseable {

        private final Network network;

        private final String topology;

        private final CpuStepExecution execution;

        private SimulationSession(
                Network network,
                String topology,
                boolean pooled,
                int workers) {

            this.network = network;
            this.topology = topology;

            execution = pooled
                    ? CpuStepExecution.pooled(network, workers)
                    : CpuStepExecution.sequential(network);
        }

        private int runStep()
                throws InterruptedException {

            return execution.runStep();
        }

        @Override
        public void close() {
            execution.close();
        }
    }

    public CyberShieldGUI() {
        this(HistoryStore.forUser());
    }

    CyberShieldGUI(HistoryStore historyStore) {

        super("CyberShield - Network Attack Containment Simulator");

        runTimer = new Timer(400, event -> {

            if (running && !closing) {
                advanceStep();
            }
        });

        runTimer.setRepeats(false);

        setDefaultCloseOperation(
                JFrame.DO_NOTHING_ON_CLOSE);

        setIconImages(java.util.List.of(DesktopIcon.image(16), DesktopIcon.image(32), DesktopIcon.image(64)));
        setSize(1280, 850);

        setMinimumSize(
                new Dimension(950, 650));

        setLocationRelativeTo(null);

        JPanel root =
                new JPanel(new BorderLayout(12, 12));

        root.setBorder(
                BorderFactory.createEmptyBorder(
                        16, 16, 16, 16));

        JTabbedPane workspaces = new JTabbedPane();

        RunHistoryPanel runHistory =
                new RunHistoryPanel(historyStore);

        // Network simulation workspace.
        workspaces.addTab(
                "Network simulation", root);

        // CUDA workspace.
        try {

            workspaces.addTab(
                    "CUDA / GPU",
                    new CudaSimulationPanel(
                            ProjectPaths.discover(),
                            runHistory::record));

        } catch (IllegalStateException unavailable) {

            JLabel message = new JLabel(
                    "Launch CyberShield from its project "
                    + "directory to use CUDA.");

            message.setBorder(
                    BorderFactory.createEmptyBorder(
                            16, 16, 16, 16));

            workspaces.addTab(
                    "CUDA / GPU", message);
        }

        // CPU parallelism workspace.
        workspaces.addTab(
                "CPU parallelism",
                new CpuDashboardPanel(
                        runHistory::record));

        // TCP and MPI workspace.
        DistributedDashboardPanel distributed =
                new DistributedDashboardPanel(
                        runHistory::record);

        workspaces.addTab(
                "Distributed", distributed);

        // Unified performance workspace.
        workspaces.addTab(
                "Performance comparison",
                new ComparisonDashboardPanel(
                        distributed,
                        runHistory::record));

        ((ComparisonDashboardPanel) workspaces.getComponentAt(4)).useArchive(historyStore);

        // History workspace.
        workspaces.addTab(
                "History and reports",
                runHistory);

        runHistory.requestReload();

        DesktopAppearance.configureNavigation(
                workspaces);

        setContentPane(workspaces);

        // Main heading.
        JPanel heading = new JPanel(new BorderLayout(12, 4));
        JLabel title = new JLabel("Network simulation");
        title.setFont(title.getFont().deriveFont(Font.BOLD, 26f));
        heading.add(title, BorderLayout.CENTER);

        DesktopOverview overview = new DesktopOverview(this, workspaces, historyStore);
        JButton overviewButton = new JButton("Application overview");
        overviewButton.addActionListener(event -> overview.show());
        heading.add(overviewButton, BorderLayout.LINE_END);

        JPanel configuration = new JPanel(new GridLayout(1, 5, 12, 0));
        configuration.setOpaque(false);
        configuration.add(field("Topology", topologyBox));
        configuration.add(field("Computers", sizeSpinner));
        configuration.add(field("Defence", defenceBox));
        configuration.add(field("Execution", modeBox));
        configuration.add(field("Workers", workerSpinner));

        // Simulation controls.
        JPanel actions =
                new JPanel(new FlowLayout(
                        FlowLayout.LEFT, 6, 0));

        actions.add(initializeButton);
        actions.add(stepButton);
        actions.add(runButton);
        actions.add(pauseButton);
        actions.add(resetButton);

        JPanel controls = new JPanel(new BorderLayout(0, 12));
        controls.setBackground(DesktopAppearance.SURFACE);
        controls.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(DesktopAppearance.BORDER),
                BorderFactory.createEmptyBorder(12, 12, 12, 12)));
        actions.setOpaque(false);
        controls.add(configuration, BorderLayout.NORTH);
        controls.add(actions, BorderLayout.CENTER);

        JPanel top =
                new JPanel(new BorderLayout(0, 12));

        top.add(heading, BorderLayout.NORTH);
        top.add(controls, BorderLayout.CENTER);

        root.add(top, BorderLayout.NORTH);

        // Network state table.
        JTable table = new JTable(tableModel);

        table.setRowHeight(28);
        table.getAccessibleContext().setAccessibleName("Computer states");
        int stateWidth = table.getFontMetrics(table.getFont()).stringWidth("COMPROMISED") + 24;
        var stateColumn = table.getColumnModel().getColumn(1);
        stateColumn.setMinWidth(stateWidth);
        stateColumn.setPreferredWidth(stateWidth + 6);
        table.setFillsViewportHeight(true);

        table.getTableHeader()
                .setReorderingAllowed(false);

        JScrollPane tableScroll =
                new JScrollPane(table);

        tableScroll.setBorder(
                BorderFactory.createTitledBorder(
                        "Computer states"));

        tableScroll.setMinimumSize(
                new Dimension(stateWidth + 236, 180));

        // Network diagram.
        JScrollPane diagramScroll =
                new JScrollPane(diagramPanel);

        JPanel diagram = new JPanel(new BorderLayout(0, 4));
        diagram.setBorder(BorderFactory.createTitledBorder("Network diagram"));
        diagram.add(diagramPanel.createControls(), BorderLayout.NORTH);
        diagram.add(diagramScroll, BorderLayout.CENTER);

        diagram.setMinimumSize(
                new Dimension(240, 180));

        JSplitPane splitPane =
                new JSplitPane(
                        JSplitPane.HORIZONTAL_SPLIT,
                        tableScroll,
                        diagram);

        splitPane.setResizeWeight(0.36);
        splitPane.setDividerLocation(stateWidth + 266);
        splitPane.setContinuousLayout(true);
        splitPane.setDividerSize(7);

        root.add(splitPane, BorderLayout.CENTER);

        // Execution status.
        JPanel footer = new JPanel(new BorderLayout(12, 3));

        footer.setBorder(
                BorderFactory.createTitledBorder(
                        "Simulation status"));

        summaryLabel.setFont(summaryLabel.getFont().deriveFont(Font.BOLD));
        footer.add(summaryLabel, BorderLayout.CENTER);
        footer.add(statusLabel, BorderLayout.SOUTH);

        JPanel playback = new JPanel(new FlowLayout(FlowLayout.LEADING, 6, 0));
        JComboBox<String> speed = new JComboBox<>(new String[]{"0.5×", "1×", "2×"});
        speed.setSelectedIndex(1);
        JLabel speedLabel = new JLabel("Playback");
        speedLabel.setLabelFor(speed);
        speed.addActionListener(event -> runTimer.setInitialDelay(new int[]{800, 400, 200}[speed.getSelectedIndex()]));
        playback.add(speedLabel);
        playback.add(speed);
        footer.add(playback, BorderLayout.LINE_END);
        root.add(footer, BorderLayout.SOUTH);

        // Button events.
        initializeButton.addActionListener(
                event -> initializeNetwork());

        modeBox.addActionListener(
                event -> refreshControls());

        stepButton.addActionListener(event -> {

            if (!running) {
                advanceStep();
            }
        });

        runButton.addActionListener(
                event -> startRunning());

        pauseButton.addActionListener(
                event -> pauseRunning());

        resetButton.addActionListener(
                event -> resetNetwork());

        addWindowListener(new WindowAdapter() {

            @Override
            public void windowClosing(WindowEvent event) {
                requestWindowClose();
            }
        });

        DesktopAppearance.polishTables(workspaces);

        refreshControls();
    }

    private static JPanel field(String title, javax.swing.JComponent input) {
        JPanel field = new JPanel(new BorderLayout(0, 4));
        field.setOpaque(false);
        JLabel label = new JLabel(title);
        label.setForeground(DesktopAppearance.MUTED);
        label.setLabelFor(input);
        field.add(label, BorderLayout.NORTH);
        field.add(input, BorderLayout.CENTER);
        return field;
    }

    private void refreshControls() {

        boolean idle =
                !busy && !running && !closing;

        boolean canStep =
                idle
                && session != null
                && !stable
                && !failed;

        topologyBox.setEnabled(idle);
        defenceBox.setEnabled(idle);
        sizeSpinner.setEnabled(idle);
        modeBox.setEnabled(idle);

        workerSpinner.setEnabled(
                idle && modeBox.getSelectedIndex() == 1);

        initializeButton.setEnabled(idle);

        stepButton.setEnabled(canStep);
        runButton.setEnabled(canStep);

        pauseButton.setEnabled(
                running && !closing);

        resetButton.setEnabled(
                idle && session != null);
    }

    private Network createNetwork(
            String topology,
            int size,
            int scenario) {

        switch (topology) {

            case "Chain":
                return NetworkFactory.createChainScenario(
                        size, scenario);

            case "Ring":
                return NetworkFactory.createRingScenario(
                        size, scenario);

            case "Star":
                return NetworkFactory.createStarScenario(
                        size, scenario);

            default:
                throw new IllegalArgumentException(
                        "Unknown topology.");
        }
    }

    private void initializeNetwork() {

        if (busy || running || closing) {
            return;
        }

        boolean pooled =
                modeBox.getSelectedIndex() == 1;

        try {

            sizeSpinner.commitEdit();

            if (pooled) {
                workerSpinner.commitEdit();
            }

        } catch (java.text.ParseException exception) {

            showInputError(
                    "Enter whole numbers for computers and workers.");

            return;
        }

        int size =
                ((Number) sizeSpinner.getValue())
                        .intValue();

        int workers =
                ((Number) workerSpinner.getValue())
                        .intValue();

        if (size < 3 || size > 1000) {

            showInputError(
                    "Computers must be between 3 and 1000.");

            return;
        }

        if (pooled
                && (workers < 1
                    || workers > 32
                    || workers > size)) {

            showInputError(
                    "Workers must be between 1 and "
                    + Math.min(32, size)
                    + " for this network.");

            return;
        }

        String topology =
                (String) topologyBox.getSelectedItem();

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

        SimulationSession previous = session;

        session = null;

        clearDisplay();

        runTimer.stop();

        busy = true;

        refreshControls();

        statusLabel.setText(
                "Preparing simulation and releasing old workers...");

        new SwingWorker<SimulationSession, Void>() {

            @Override
            protected SimulationSession doInBackground() {

                if (previous != null) {
                    previous.close();
                }

                Network freshNetwork =
                        createNetwork(
                                topology, size, scenario);

                return new SimulationSession(
                        freshNetwork,
                        topology,
                        pooled,
                        workers);
            }

            @Override
            protected void done() {

                try {

                    session = get();

                    currentStep = 0;

                    stable = false;
                    failed = false;
                    pauseRequested = false;

                    String defence = "No defence";

                    if (scenario == NetworkFactory.ISOLATION) {

                        defence = "Computer 1 isolated";

                    } else if (
                            scenario == NetworkFactory.PROTECTION) {

                        defence = "Computer "
                                + (size / 2 + 1)
                                + " protected";
                    }

                    String mode = pooled

                            ? "Pooled Parallel ("
                                + workers + " workers)"

                            : "Sequential";

                    activeDescription =
                            topology
                            + " | " + defence
                            + " | " + mode;

                    displayNetwork();

                    statusLabel.setText(
                            activeDescription
                            + " | Step 0 | Ready");

                } catch (InterruptedException exception) {

                    Thread.currentThread().interrupt();

                    statusLabel.setText(
                            "Initialization interrupted.");

                } catch (ExecutionException exception) {

                    statusLabel.setText(
                            "Initialization failed.");

                    showError(
                            "Initialization error",
                            exception.getCause());

                } finally {
                    finishOperation();
                }
            }

        }.execute();
    }

    private void showInputError(String message) {

        JOptionPane.showMessageDialog(
                this,
                message,
                "Invalid configuration",
                JOptionPane.WARNING_MESSAGE);
    }

    private void startRunning() {

        if (busy
                || running
                || closing
                || session == null
                || stable
                || failed) {

            return;
        }

        running = true;

        pauseRequested = false;

        refreshControls();

        advanceStep();
    }

    private void pauseRunning() {

        if (!running || closing) {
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

        if (busy
                || closing
                || session == null
                || stable
                || failed) {

            return;
        }

        SimulationSession activeSession = session;

        busy = true;

        refreshControls();

        statusLabel.setText(
                activeDescription
                + " | Computing step "
                + (currentStep + 1));

        new SwingWorker<Integer, Void>() {

            @Override
            protected Integer doInBackground()
                    throws Exception {

                return activeSession.runStep();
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
                        DesktopAppearance.notifyStatus(CyberShieldGUI.this, "Simulation stable at step " + currentStep, false);
                        runTimer.stop();
                    }

                    String state;

                    if (stable) {

                        state =
                                "Stopped: no further spread";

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
                            + " | Newly compromised: "
                            + newlyCompromised
                            + " | " + state);

                } catch (InterruptedException exception) {

                    Thread.currentThread().interrupt();

                    failStep(
                            "Step interrupted. "
                            + "Initialize a fresh network.");

                } catch (ExecutionException exception) {

                    failStep(
                            "Step failed. "
                            + "Initialize a fresh network.");

                    showError(
                            "Simulation error",
                            exception.getCause());

                } finally {

                    pauseRequested = false;

                    finishOperation();

                    if (!closing
                            && running
                            && !stable
                            && !failed) {

                        runTimer.restart();
                    }
                }
            }

        }.execute();
    }

    private void failStep(String message) {

        running = false;

        failed = true;

        runTimer.stop();

        statusLabel.setText(message);
    }

    private void showError(
            String title,
            Throwable failure) {

        if (!closing) {

            JOptionPane.showMessageDialog(
                    this,
                    String.valueOf(failure),
                    title,
                    JOptionPane.ERROR_MESSAGE);
        }
    }

    private void displayNetwork() {

        Network network = session.network;

        tableModel.setRowCount(0);

        int compromised = 0;

        for (int id = 1;
                id <= network.getSize();
                id++) {

            ComputerNode computer =
                    network.getComputer(id);

            if (computer.isCompromised()) {
                compromised++;
            }

            tableModel.addRow(new Object[]{

                computer.getId(),

                computer.isCompromised()
                        ? "COMPROMISED"
                        : "HEALTHY",

                computer.isIsolated()
                        ? "Yes"
                        : "No",

                computer.isProtected()
                        ? "Yes"
                        : "No"
            });
        }

        diagramPanel.showNetwork(
                network,
                session.topology);

        summaryLabel.setText(
                "Step " + currentStep + "    |    Computers: " + network.getSize()
                + "    |    Compromised: " + compromised
                + "    |    Healthy: "
                + (network.getSize() - compromised));
    }

    private void clearDisplay() {

        currentStep = 0;

        stable = false;
        failed = false;
        pauseRequested = false;

        activeDescription = "";

        tableModel.setRowCount(0);

        diagramPanel.clearNetwork();

        summaryLabel.setText(
                "No network initialized.");
    }

    private void resetNetwork() {

        if (busy || running || closing) {
            return;
        }

        releaseSession();
    }

    private void requestWindowClose() {

        if (closing) {
            return;
        }

        closing = true;

        running = false;

        runTimer.stop();

        refreshControls();

        statusLabel.setText(
                "Closing after current work finishes...");

        if (!busy) {

            if (session == null) {

                dispose();

            } else {

                releaseSession();
            }
        }
    }

    private void releaseSession() {

        SimulationSession previous = session;

        session = null;

        running = false;

        runTimer.stop();

        busy = true;

        clearDisplay();

        refreshControls();

        statusLabel.setText(
                closing

                ? "Closing worker pool..."

                : "Releasing workers...");

        new SwingWorker<Void, Void>() {

            @Override
            protected Void doInBackground() {

                if (previous != null) {
                    previous.close();
                }

                return null;
            }

            @Override
            protected void done() {

                try {

                    get();

                    statusLabel.setText(
                            "Choose settings, then initialize the network.");

                } catch (InterruptedException exception) {

                    Thread.currentThread().interrupt();

                    statusLabel.setText(
                            "Worker cleanup interrupted.");

                } catch (ExecutionException exception) {

                    statusLabel.setText(
                            "Worker cleanup failed.");

                    showError(
                            "Cleanup error",
                            exception.getCause());

                } finally {

                    finishOperation();
                }
            }

        }.execute();
    }

    private void finishOperation() {

        busy = false;

        if (closing) {

            running = false;

            runTimer.stop();

            if (session == null) {

                dispose();

            } else {

                releaseSession();
            }

            return;
        }

        refreshControls();
    }

    public static void main(String[] args) {

        SwingUtilities.invokeLater(() -> {

            DesktopAppearance.install();

            CyberShieldGUI window =
                    new CyberShieldGUI();

            if (!java.util.Arrays.asList(args).contains("--smoke-test")) DesktopPreferences.restoreWindow(window);
            window.setVisible(true);
        });
    }
}