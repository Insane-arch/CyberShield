package cybershield;

import java.awt.Component;
import java.awt.Container;
import java.awt.Dimension;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JTextArea;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.JFrame;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

public final class LocalApplicationChecks {
    private LocalApplicationChecks() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 1 && args[0].equals("--missing-mpi")) {
            expectMissingMpi();
            return;
        }
        missingDependencies();
        responsiveComparison();
        accessibleInputs();
        window();
        history();
        if (args.length > 0) {
            distributed(Path.of(args[0]));
        }
        System.out.println("Local desktop checks passed.");
    }

    private static void accessibleInputs() throws Exception {
        onEdt(() -> {
            var comparison = new ComparisonDashboardPanel(new DistributedDashboardPanel());
            var computers = find(comparison, JSpinner.class, spinner -> "Computers".equals(spinner.getAccessibleContext().getAccessibleName()));
            var workers = find(comparison, JSpinner.class, spinner -> "CPU workers".equals(spinner.getAccessibleContext().getAccessibleName()));
            computers.setValue(3);
            require((int) workers.getValue() == 3, "Worker bounds update when the network shrinks");
            ((JSpinner.DefaultEditor) computers.getEditor()).getTextField().setText("invalid");
            button(comparison, "Run comparison").doClick(0);
            var status = find(comparison, JLabel.class, label -> "Comparison execution status".equals(label.getAccessibleContext().getAccessibleName()));
            require(status.getText().equals("Check the comparison settings."), "Invalid typed input is reported in the accessible status");
            return null;
        });
    }

    private static void responsiveComparison() throws Exception {
        var engineStarted = new java.util.concurrent.CountDownLatch(1);
        var releaseEngine = new java.util.concurrent.CountDownLatch(1);
        var outcome = new java.util.concurrent.CompletableFuture<ComparisonRun>();
        var request = new ComparisonRequest(new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 8, 2, 1),
                java.util.Set.of(ComparisonMode.CUDA_GPU), 2, 128, null, false, null);
        var service = new ComparisonService(() -> {
            engineStarted.countDown();
            try {
                if (!releaseEngine.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
                    throw new AssertionError("The UI did not release the simulated dependency.");
                }
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
            }
            throw new IllegalStateException("Controlled dependency unavailable");
        });
        var thread = onEdt(() -> service.start(request, ignored -> {}, outcome::complete, outcome::completeExceptionally));
        try {
            require(engineStarted.await(10, java.util.concurrent.TimeUnit.SECONDS), "Background dependency was reached");
            require(onEdt(() -> SwingUtilities.isEventDispatchThread() && !outcome.isDone()),
                    "EDT handles events while dependency remains blocked");
        } finally {
            releaseEngine.countDown();
        }
        require(outcome.get(10, java.util.concurrent.TimeUnit.SECONDS).rows().getLast().failure().contains("Controlled"),
                "Failure completes the asynchronous run");
        thread.join();
    }

    private static void missingDependencies() throws Exception {
        var childBuilder = new ProcessBuilder(DistributedPrograms.javaExecutable().toString(), "-cp", System.getProperty("java.class.path"),
                LocalApplicationChecks.class.getName(), "--missing-mpi").redirectErrorStream(true);
        childBuilder.environment().remove("MPJ_HOME");
        var child = childBuilder.start();
        try {
            require(child.waitFor(10, java.util.concurrent.TimeUnit.SECONDS), "MPJ dependency check completed");
            String diagnostic = new String(child.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            require(child.exitValue() == 0 && diagnostic.contains("Set MPJ_HOME"), "Missing MPJ guidance");
        } finally {
            child.destroyForcibly();
        }
        var absent = Files.createTempDirectory("cybershield-missing-worker-classes-");
        var config = new DistributedConfiguration(absent, DistributedIntegrationChecks.reserveEndpoints(), 250, 250);
        try {
            new DistributedCoordinatorService().execute(config, null);
            throw new AssertionError("Missing worker bytecode was accepted.");
        } catch (IllegalArgumentException expected) {
            require(expected.getMessage().contains("MultiWorkerCoordinator.class"), "Missing collaborator class guidance");
        }
    }

    private static void expectMissingMpi() {
        try {
            MpjEnvironment.discover();
            throw new AssertionError("Missing MPJ_HOME was accepted.");
        } catch (IllegalArgumentException expected) {
            System.out.println(expected.getMessage());
        }
    }

    private static void window() throws Exception {
        var store = new HistoryStore(Files.createTempDirectory("cybershield-window-"));
        onEdt(() -> {
            var frame = new CyberShieldGUI(store);
            try {
                frame.addNotify();
                frame.validate();
                require(frame.isDisplayable(), "Root frame initialized");
                require(frame.getDefaultCloseOperation() == JFrame.DO_NOTHING_ON_CLOSE, "Controlled shutdown path");
                require(frame.getMinimumSize().equals(new Dimension(950, 650)), "Defined desktop minimum");
                require(frame.getContentPane() instanceof JTabbedPane, "Application navigation mounted");
                verifyNavigation((JTabbedPane) frame.getContentPane());
            } finally {
                frame.dispose();
            }
            return null;
        });
    }

    private static void verifyNavigation(JTabbedPane navigation) {
        var expected = List.of("Network simulation", "CUDA / GPU", "CPU parallelism", "Distributed",
                "Performance comparison", "History and reports");
        require(navigation.getTabCount() == expected.size(), "Every workspace is mounted");
        require(navigation.getSelectedIndex() == 0, "Network simulation opens first");
        for (int index = 0; index < expected.size(); index++) {
            require(navigation.getTitleAt(index).equals(expected.get(index)), "Workspace title " + expected.get(index));
            navigation.setSelectedIndex(index);
            require(navigation.getSelectedComponent() == navigation.getComponentAt(index) && navigation.getSelectedComponent().isVisible(),
                    "Selected workspace is displayed: " + expected.get(index));
        }
        navigation.setSelectedIndex(0);
    }

    private static void distributed(Path classes) throws Exception {
        var records = new ArrayList<HistoryRecord>();
        var missingClasses = Files.createTempDirectory("cybershield-ui-missing-coordinator-");
        var endpoints = DistributedIntegrationChecks.reserveEndpoints();
        var panel = onEdt(() -> {
            var workspace = new DistributedDashboardPanel(records::add);
            find(workspace, JTextField.class, field -> "Sultan’s compiled classes".equals(field.getAccessibleContext().getAccessibleName()))
                    .setText(missingClasses.toString());
            for (int index = 0; index < endpoints.size(); index++) {
                String name = "Worker " + (index + 1) + " port";
                find(workspace, JSpinner.class, spinner -> name.equals(spinner.getAccessibleContext().getAccessibleName()))
                        .setValue(endpoints.get(index).port());
            }
            find(workspace, JCheckBox.class, check -> check.getText().startsWith("Launch three local")).setSelected(true);
            button(workspace, "Run distributed comparison").doClick(0);
            require(!button(workspace, "Run local MPI batch").isEnabled(), "One distributed run owns the workspace");
            return workspace;
        });
        await(() -> find(panel, JLabel.class, label -> "Distributed execution status".equals(label.getAccessibleContext().getAccessibleName()))
                .getText().contains("failed"));
        onEdt(() -> {
            require(records.isEmpty(), "Failed worker run never creates a completed history record");
            var output = find(panel, JTextArea.class, text -> "Coordinator output".equals(text.getAccessibleContext().getAccessibleName()));
            require(output.getText().contains("WorkerServer.class"), "Worker failure has actionable diagnostics");
            find(panel, JTextField.class, field -> "Sultan’s compiled classes".equals(field.getAccessibleContext().getAccessibleName()))
                    .setText(classes.toString());
            button(panel, "Run distributed comparison").doClick(0);
            return null;
        });
        await(() -> records.size() == 1);
        onEdt(() -> {
            var table = find(panel, JTable.class, result -> "Worker results".equals(result.getAccessibleContext().getAccessibleName()));
            require(table.getRowCount() == 3 && records.getFirst().simulation().rows().size() == 3, "Worker results and history");
            button(panel, "Run local MPI batch").doClick(0);
            return null;
        });
        await(() -> records.size() == 2);
        onEdt(() -> {
            var table = find(panel, JTable.class, result -> "MPI rank results".equals(result.getAccessibleContext().getAccessibleName()));
            require(table.getRowCount() == 12 && records.getLast().simulation().rows().size() == 12, "MPI results and history");
            var window = new JFrame();
            try {
                window.setContentPane(panel);
                window.addNotify();
                button(panel, "Run distributed comparison").doClick(0);
            } finally {
                window.dispose();
            }
            return null;
        });
        await(() -> find(panel, JLabel.class, label -> "Distributed execution status".equals(label.getAccessibleContext().getAccessibleName()))
                .getText().equals("Coordinator run cancelled."));
        onEdt(() -> {
            require(records.size() == 2, "Closing the window does not save an incomplete run");
            return null;
        });
    }

    private static void history() throws Exception {
        var root = Files.createTempDirectory("cybershield-history-workflow-");
        var store = new HistoryStore(root.resolve("history"));
        var view = onEdt(() -> {
            var report = new RunHistoryPanel(store);
            var cpu = new CpuDashboardPanel(report::record);
            button(cpu, "Run CPU simulation").doClick(0);
            return report;
        });
        var name = "Simulation history";
        await(() -> find(view, JTable.class, table -> name.equals(table.getAccessibleContext().getAccessibleName())).getRowCount() == 1);
        onEdt(() -> {
            var table = find(view, JTable.class, grid -> name.equals(grid.getAccessibleContext().getAccessibleName()));
            table.setRowSelectionInterval(0, 0);
            require(button(view, "Export CSV…").isEnabled() && button(view, "Save report…").isEnabled(), "Selected run enables export");
            require(view.selected().simulation().rows().size() > 1, "Completed CPU steps available in the history view");
            var search = find(view, JTextField.class, input -> "Search runs".equals(input.getAccessibleContext().getAccessibleName()));
            search.setText("no matching execution");
            require(table.getRowCount() == 0, "Search filters unmatched runs");
            search.setText("sequential");
            require(table.getRowCount() == 1, "Case-insensitive search restores the completed run");
            return null;
        });
        var saved = new HistoryStore(store.directory()).load().records().getFirst();
        var csv = HistoryExportFile.write(root.resolve("simulation.csv"), HistoryExportFile.Format.CSV, false,
                writer -> HistoryExports.simulationCsv(writer, saved));
        var report = HistoryExportFile.write(root.resolve("simulation.md"), HistoryExportFile.Format.MARKDOWN, false,
                writer -> HistoryReports.markdown(writer, saved, HistoryReportOptions.DEFAULT));
        require(CsvReader.read(csv).size() == saved.resultRows() + 1, "Export from reopened history");
        require(Files.readString(report).contains(saved.id().toString()), "Report preserves the saved run identity");
    }

    private static JButton button(Container root, String caption) {
        return find(root, JButton.class, button -> caption.equals(button.getText()));
    }

    private static <T> T find(Component root, Class<T> type, Predicate<T> matching) {
        return components(root).filter(type::isInstance).map(type::cast).filter(matching).findFirst().orElseThrow();
    }

    private static Stream<Component> components(Component root) {
        return root instanceof Container parent
                ? Stream.concat(Stream.of(root), Stream.of(parent.getComponents()).flatMap(LocalApplicationChecks::components))
                : Stream.of(root);
    }

    private static void await(BooleanSupplier done) throws Exception {
        long until = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        do {
            if (onEdt(done::getAsBoolean)) {
                return;
            }
            Thread.sleep(25);
        } while (System.nanoTime() < until);
        throw new AssertionError("Timed out waiting for a desktop task.");
    }

    private static <T> T onEdt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name);
        }
    }
}
