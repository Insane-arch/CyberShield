package cybershield;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.concurrent.ExecutionException;
import javax.swing.*;

final class DesktopOverview {
    private record Snapshot(String cuda, String gpu, String tcp, String mpi, List<String> recent, int available) {}

    private final JFrame owner;
    private final JTabbedPane workspaces;
    private final HistoryStore history;
    private JDialog dialog;
    private SwingWorker<Snapshot, Void> refresh;

    DesktopOverview(JFrame owner, JTabbedPane workspaces, HistoryStore history) {
        this.owner = owner;
        this.workspaces = workspaces;
        this.history = history;
    }

    void show() {
        if (dialog != null && dialog.isDisplayable()) {
            dialog.toFront();
            return;
        }
        dialog = new JDialog(owner, "CyberShield overview");
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);

        JPanel page = new JPanel(new BorderLayout(0, 14));
        page.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));
        JPanel cards = new JPanel(new GridLayout(0, 2, 12, 12));
        int cores = Runtime.getRuntime().availableProcessors();
        String cpu = System.getenv("PROCESSOR_IDENTIFIER");
        cards.add(DesktopAppearance.card("Processor · " + cores + " logical CPUs",
                cpu == null ? System.getProperty("os.arch") : cpu.replace(", GenuineIntel", ""), true));
        cards.add(DesktopAppearance.card("Java runtime", Runtime.version().toString(), true));
        JLabel cuda = new JLabel();
        JLabel gpu = new JLabel();
        JLabel tcp = new JLabel();
        JLabel mpi = new JLabel();
        addReading(cards, "CUDA binaries", cuda);
        addReading(cards, "CUDA device probe", gpu);
        addReading(cards, "Distributed backend", tcp);
        addReading(cards, "MPJ Express", mpi);
        JLabel readiness = new JLabel("Checking local dependencies…");
        readiness.setFont(readiness.getFont().deriveFont(java.awt.Font.BOLD, 17f));
        JPanel summary = new JPanel(new BorderLayout(0, 10));
        summary.add(readiness, BorderLayout.NORTH);
        summary.add(cards, BorderLayout.CENTER);
        page.add(summary, BorderLayout.NORTH);

        JList<String> recent = new JList<>();
        recent.setVisibleRowCount(5);
        recent.setFocusable(false);
        recent.getAccessibleContext().setAccessibleName("Recent recorded activity");
        JScrollPane scroll = new JScrollPane(recent);
        scroll.setBorder(BorderFactory.createTitledBorder("Recent recorded activity"));
        page.add(scroll, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING));
        JButton check = new JButton("Refresh");
        check.addActionListener(event -> refresh(check, readiness, cuda, gpu, tcp, mpi, recent));
        actions.add(check);
        for (int index : new int[] {1, 2, 3, 5}) {
            JButton go = new JButton(workspaces.getTitleAt(index));
            go.addActionListener(event -> {
                workspaces.setSelectedIndex(index);
                dialog.dispose();
                owner.toFront();
            });
            actions.add(go);
        }
        page.add(actions, BorderLayout.SOUTH);
        DesktopAppearance.polishTables(page);
        dialog.setContentPane(page);
        dialog.getRootPane().registerKeyboardAction(event -> dialog.dispose(),
                KeyStroke.getKeyStroke("ESCAPE"), JComponent.WHEN_IN_FOCUSED_WINDOW);
        dialog.pack();
        dialog.setSize(Math.max(800, dialog.getWidth()), dialog.getHeight());
        dialog.setMinimumSize(new Dimension(dialog.getWidth(), dialog.getHeight()));
        dialog.setLocationRelativeTo(owner);
        dialog.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent event) {
                if (event.getWindow() == dialog && refresh != null) refresh.cancel(true);
            }
        });
        dialog.setVisible(true);
        check.doClick(0);
    }

    private static void addReading(JPanel cards, String title, JLabel reading) {
        JPanel card = DesktopAppearance.card(title, "Checking...", false);
        JLabel placeholder = (JLabel) ((BorderLayout) card.getLayout()).getLayoutComponent(BorderLayout.CENTER);
        card.remove(placeholder);
        reading.setFont(placeholder.getFont());
        reading.getAccessibleContext().setAccessibleName(title);
        card.add(reading, BorderLayout.CENTER);
        cards.add(card);
    }

    private void refresh(JButton button, JLabel readiness, JLabel cuda, JLabel gpu, JLabel tcp, JLabel mpi, JList<String> recent) {
        button.setEnabled(false);
        readiness.setText("Checking local dependencies…");
        for (JLabel reading : new JLabel[] {cuda, gpu, tcp, mpi}) {
            reading.setText("Checking...");
            reading.setToolTipText(null);
        }
        recent.setListData(new String[] {"Loading saved runs..."});
        JDialog window = dialog;
        refresh = new SwingWorker<>() {
            @Override protected Snapshot doInBackground() throws InterruptedException {
                return inspect(history);
            }

            @Override protected void done() {
                if (isCancelled() || !window.isDisplayable()) return;
                button.setEnabled(true);
                try {
                    Snapshot current = get();
                    readiness.setText(current.available() + " of 4 local dependency checks passed");
                    showReading(cuda, current.cuda());
                    showReading(gpu, current.gpu());
                    showReading(tcp, current.tcp());
                    showReading(mpi, current.mpi());
                    recent.setListData(current.recent().toArray(String[]::new));
                } catch (ExecutionException failure) {
                    readiness.setText("Dependency check failed");
                    readiness.setToolTipText(failure.getCause().toString());
                    for (JLabel reading : new JLabel[] {cuda, gpu, tcp, mpi}) showReading(reading, "Check failed");
                    recent.setListData(new String[] {"Refresh failed. Try again."});
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
        };
        refresh.execute();
    }

    private static void showReading(JLabel label, String value) {
        label.setText(value);
        label.setToolTipText(value);
    }

    private static Snapshot inspect(HistoryStore history) throws InterruptedException {
        int available = 0;
        String cuda = "Project directory unavailable";
        String gpu = "Device information unavailable";
        String tcp = "Project directory unavailable";
        String mpi = "Choose MPJ Express in Settings";
        try {
            ProjectPaths paths = ProjectPaths.discover();
            boolean executable = Files.isRegularFile(paths.getCudaDeviceInfoExecutable());
            boolean built = executable && Files.isRegularFile(paths.getCudaContainmentExecutable());
            cuda = built ? "Both executables found" : "Build CUDA binaries · see F1";
            boolean backend = DesktopNetwork.preferredBackend(paths.getProjectRoot()) != null;
            tcp = backend ? "Local classes found" : "Select compiled classes in Settings";
            if (backend) available++;
            if (built) available++;
            if (executable) {
                var result = new CudaDeviceInfoService(paths).retrieve();
                if (result.isReady()) available++;
                gpu = result.isReady() ? result.getDevice(0).name()
                        + (result.deviceCount() > 1 ? " (+" + (result.deviceCount() - 1) + ")" : "")
                        : "Check GPU information in CUDA";
            }
        } catch (IllegalStateException unavailable) {
            gpu = "Check GPU information in CUDA";
        }
        try {
            MpjEnvironment.preferred();
            mpi = "Runtime libraries found";
            available++;
        } catch (IllegalArgumentException unavailable) {
            // The setup message remains visible.
        }
        List<String> recent;
        try {
            var saved = history.load();
            var date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault());
            recent = saved.records().stream().limit(5)
                    .map(run -> date.format(run.completedAt()) + "  |  " + run.workspace() + "  |  " + run.execution())
                    .toList();
            if (recent.isEmpty()) recent = List.of(saved.problems().isEmpty() ? "No saved runs yet" : "Saved runs could not be read");
        } catch (IOException unavailable) {
            recent = List.of("History unavailable");
        }
        return new Snapshot(cuda, gpu, tcp, mpi, recent, available);
    }
}
