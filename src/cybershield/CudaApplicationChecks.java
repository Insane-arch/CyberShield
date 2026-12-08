package cybershield;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JTextField;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

public final class CudaApplicationChecks {
    private CudaApplicationChecks() {}

    public static void main(String[] args) throws Exception {
        if (args.length == 0 || args[0].equals("gui")) {
            checkSimulationWorkspace();
        }
        if (args.length == 0 || args[0].equals("config")) {
            checkWorkloadConsistency();
        }
        if (args.length == 1 && args[0].equals("benchmark")) {
            checkBenchmarkWorkspace(false);
        }
        if (args.length == 0 || args[0].equals("csv")) {
            checkBenchmarkWorkspace(true);
        }
        if (args.length == 0 || args[0].equals("errors")) {
            checkFailureRecovery();
        }
        if (args.length == 0 || args[0].equals("sweep")) {
            checkBlockSweepWorkspace();
        }
        if (args.length == 0 || args[0].equals("memory")) {
            checkMemoryDashboard();
        }
        if (args.length == 0 || args[0].equals("cpu")) {
            checkCpuDashboard();
        }
        System.out.println("CyberShield application checks passed.");
    }

    private static void checkWorkloadConsistency() throws Exception {
        var service = new CudaSimulationService(ProjectPaths.discover());
        var workloads = new CudaSimulationConfig[]{
                new CudaSimulationConfig(3, 0, 32),
                new CudaSimulationConfig(33, 9, 32),
                new CudaSimulationConfig(65, 64, 64)
        };
        for (var workload : workloads) {
            var result = service.run(workload);
            require(result.configuration().equals(workload), "native configuration must match request");
            require(result.geometry().threadsPerBlock() == workload.blockSize()
                    && result.geometry().blockCount() == workload.gpuBlocks(), "native launch geometry");
            require(result.scenarios().get(0).gpuCompromised() == Math.min(workload.steps() + 1, workload.computers()),
                    "step budget must limit baseline propagation");
            require(result.scenarios().size() == result.scenarioTimings().size(), "scenario timing alignment");
        }
    }

    private static CyberShieldGUI isolatedWindow() throws Exception {
        var history = new HistoryStore(Files.createTempDirectory("cybershield-cuda-window-"));
        return onEdt(() -> new CyberShieldGUI(history));
    }

    private static void checkSimulationWorkspace() throws Exception {
        var window = isolatedWindow();
        try {
            var run = onEdt(() -> {
                var navigation = (JTabbedPane) window.getContentPane();
                require(navigation.getTitleAt(0).equals("Network simulation"), "CPU workspace entry");
                var workspace = (CudaSimulationPanel) tab(navigation, "CUDA / GPU");
                var button = button(workspace, "Run CUDA");
                button.doClick(0);
                require(!button.isEnabled(), "CUDA work runs with controls disabled");
                return button;
            });
            await(() -> run.isEnabled());
            onEdt(() -> {
                var workspace = (CudaSimulationPanel) tab((JTabbedPane) window.getContentPane(), "CUDA / GPU");
                var table = find(workspace, JTable.class, candidate ->
                        "CUDA scenario results".equals(candidate.getAccessibleContext().getAccessibleName()));
                require(table.getRowCount() == 4 && table.getValueAt(0, 1).equals(100)
                        && table.getValueAt(0, 2).equals(100), "all native scenario rows show verified CPU/GPU totals");
                return null;
            });
        } finally {
            onEdt(() -> {
                window.dispose();
                return null;
            });
        }
    }

    private static void checkBenchmarkWorkspace(boolean checkTables) throws Exception {
        Path directory = Files.createTempDirectory("CyberShield GUI benchmark (test) ");
        try {
            var paths = prepareWorkspace(directory, true);
            var workspace = onEdt(() -> new CudaSimulationPanel(paths));
            onEdt(() -> {
                spinner(workspace, "Computers").setValue(3);
                spinner(workspace, "Warm-ups").setValue(0);
                spinner(workspace, "Measured trials").setValue(1);
                button(workspace, "Run benchmark").doClick(0);
                require(!button(workspace, "Run CUDA").isEnabled(), "simulation must wait for the benchmark");
                return null;
            });
            await(() -> button(workspace, "Run benchmark").isEnabled());
            onEdt(() -> {
                require(hasLabel(workspace, "Benchmark verified."), "native benchmark completed");
                require(button(workspace, "Run CUDA").isEnabled(), "simulation controls restored after benchmark");
                return null;
            });
            try (var output = Files.list(paths.getOutputDirectory())) {
                var names = output.map(path -> path.getFileName().toString()).toList();
                require(names.stream().anyMatch(name -> name.endsWith("-trials.csv"))
                        && names.stream().anyMatch(name -> name.endsWith("-summary.csv")), "benchmark CSV exports");
            }
            await(() -> hasLabel(workspace, "1 measured trials from ")
                    && hasLabel(workspace, "1 configurations from "));
            if (checkTables) {
                onEdt(() -> {
                    var trials = namedTable(workspace, "Measured CUDA benchmark trials");
                    var summary = namedTable(workspace, "CUDA benchmark statistical summary");
                    require(trials.getRowCount() == 1 && trials.getValueAt(0, 1).equals(3)
                            && trials.getValueAt(0, 2).equals(2) && trials.getValueAt(0, 4).equals(1),
                            "displayed trial row matches exported workload");
                    require(summary.getRowCount() == 1 && summary.getValueAt(0, 4).equals(0)
                            && summary.getValueAt(0, 5).equals(1),
                            "summary row shows selected warm-ups and measured trials");
                    return null;
                });
            }
        } finally {
            cleanWorkspace(directory);
        }
    }

    private static void checkBlockSweepWorkspace() throws Exception {
        var window = isolatedWindow();
        try {
            var sweep = onEdt(() -> {
                var navigation = (JTabbedPane) window.getContentPane();
                navigation.setSelectedIndex(navigation.indexOfTab("CUDA / GPU"));
                var cuda = (Container) tab(navigation, "CUDA / GPU");
                var benchmarks = find(cuda, CudaBenchmarkPanel.class, panel -> true);
                var tabs = find(benchmarks, JTabbedPane.class, pane -> pane.indexOfTab("Block sizes") >= 0);
                tabs.setSelectedIndex(tabs.indexOfTab("Block sizes"));
                var panel = (CudaBlockSweepPanel) tab(tabs, "Block sizes");
                var label = find(panel, JLabel.class, item -> item.getText().equals("Chain sizes"));
                ((JTextField) label.getLabelFor()).setText("3, 33");
                spinner(panel, "Sweep warm-ups").setValue(0);
                spinner(panel, "Sweep measured trials").setValue(1);
                for (String size : List.of("128", "256", "512", "1024")) {
                    find(panel, JCheckBox.class, box -> box.getText().equals(size)).setSelected(false);
                }
                var run = button(panel, "Run block-size sweep");
                run.doClick(0);
                require(!button(cuda, "Run CUDA").isEnabled(), "sweep owns the CUDA execution controls");
                require(button(panel, "Cancel sweep").isEnabled(), "sweep exposes cancellation");
                return panel;
            });
            await(() -> button(sweep, "Run block-size sweep").isEnabled());
            onEdt(() -> {
                require(hasLabel(sweep, "Block-size sweep verified."), "sweep completion");
                var table = namedTable(sweep, "CUDA block-size sweep results");
                require(table.getRowCount() == 4 && table.getValueAt(2, 0).equals(33)
                        && table.getValueAt(2, 2).equals(32)
                        && table.getValueAt(2, 8).equals(2) && table.getValueAt(2, 9).equals(64)
                        && table.getValueAt(2, 11).equals(31), "sweep workload and measured launch results");
                require(button(sweep, "Export CSV bundle").isEnabled(), "export available for a completed sweep");
                return null;
            });
            var before = onEdt(() -> tableValues(namedTable(sweep, "CUDA block-size sweep results")));
            Path directory = Files.createTempDirectory("CyberShield block-size workflow ");
            try {
                Path bundle = directory.resolve("exported sweep");
                onEdt(() -> {
                    sweep.exportBundle(bundle);
                    return null;
                });
                await(() -> hasLabel(sweep, "CSV bundle exported."));
                require(CudaBlockSweepCsv.readBundle(bundle).measuredTrials().size() == 4,
                        "verified CSV bundle contains all measured trials");
                onEdt(() -> {
                    sweep.importBundle(bundle);
                    return null;
                });
                await(() -> hasLabel(sweep, "CSV bundle imported."));
                var after = onEdt(() -> tableValues(namedTable(sweep, "CUDA block-size sweep results")));
                require(before.equals(after), "GUI results restored exactly after CSV round trip");
            } finally {
                cleanWorkspace(directory);
            }
        } finally {
            onEdt(() -> {
                window.dispose();
                return null;
            });
        }
    }

    private static void checkMemoryDashboard() throws Exception {
        var window = isolatedWindow();
        try {
            var dashboard = onEdt(() -> {
                var navigation = (JTabbedPane) window.getContentPane();
                navigation.setSelectedIndex(navigation.indexOfTab("CUDA / GPU"));
                var cuda = (Container) tab(navigation, "CUDA / GPU");
                var tabs = find(cuda, JTabbedPane.class, pane -> pane.indexOfTab("Memory optimization") >= 0);
                tabs.setSelectedIndex(tabs.indexOfTab("Memory optimization"));
                var memory = (CudaMemoryDashboard) tab(tabs, "Memory optimization");
                memory.compare(Path.of("docs/benchmarks/cuda-memory-baseline-repeated.csv"),
                        Path.of("docs/benchmarks/cuda-memory-optimized.csv"));
                require(!button(cuda, "Run CUDA").isEnabled(), "memory comparison owns the workspace while calculating");
                return memory;
            });
            await(() -> hasLabel(dashboard, "24 verified memory comparisons."));
            onEdt(() -> {
                var chart = namedTable(dashboard, "CUDA memory timing comparison");
                require(chart.getRowCount() == 4 && (Double) chart.getValueAt(0, 3) > (Double) chart.getValueAt(0, 4),
                        "initial GPU total comparison uses real measurements");
                var metric = find(dashboard, JComboBox.class, choice ->
                        "CUDA memory interval".equals(choice.getAccessibleContext().getAccessibleName()));
                metric.setSelectedItem(CudaMemoryComparison.Metric.DOWNLOAD);
                require((Double) chart.getValueAt(0, 6) < 0, "UI displays the observed download regression");
                button(dashboard, "Open RTX 3060 report").doClick(0);
                return null;
            });
            await(() -> hasLabel(dashboard, "RTX 3060 archive · 24 verified memory comparisons."));
            onEdt(() -> {
                var chart = namedTable(dashboard, "CUDA memory timing comparison");
                require(Math.abs((Double) chart.getValueAt(0, 3) - 1.8659) < 1e-10
                        && Math.abs((Double) chart.getValueAt(0, 4) - 0.6753) < 1e-10,
                        "the archive shows the documented 129-computer, zero-step medians");
                return null;
            });
        } finally {
            onEdt(() -> {
                window.dispose();
                return null;
            });
        }
    }

    private static void checkCpuDashboard() throws Exception {
        var window = isolatedWindow();
        Path directory = Files.createTempDirectory("CyberShield CPU dashboard ");
        try {
            var dashboard = onEdt(() -> {
                var navigation = (JTabbedPane) window.getContentPane();
                navigation.setSelectedIndex(navigation.indexOfTab("CPU parallelism"));
                var cpu = (CpuDashboardPanel) tab(navigation, "CPU parallelism");
                var topology = find(cpu, JLabel.class, label -> "Topology".equals(label.getText()));
                ((JComboBox<?>) topology.getLabelFor()).setSelectedItem(CpuWorkload.Topology.STAR);
                var defence = find(cpu, JLabel.class, label -> "Defence".equals(label.getText()));
                ((JComboBox<?>) defence.getLabelFor()).setSelectedItem(CpuWorkload.Defence.PROTECT);
                var mode = find(cpu, JLabel.class, label -> "Execution mode".equals(label.getText()));
                ((JComboBox<?>) mode.getLabelFor()).setSelectedItem(CpuExecutionResult.Mode.POOLED);
                spinner(cpu, "Computers").setValue(7);
                spinner(cpu, "Simulation steps").setValue(3);
                button(cpu, "Run CPU simulation").doClick(0);
                button(cpu, "Cancel CPU run").doClick(0);
                return cpu;
            });
            await(() -> hasLabel(dashboard, "CPU run cancelled."));
            onEdt(() -> {
                button(dashboard, "Run CPU simulation").doClick(0);
                return null;
            });
            await(() -> hasLabel(dashboard, "CPU simulation finished with 6 compromised computers."));
            onEdt(() -> {
                require(namedTable(dashboard, "CPU simulation step history").getRowCount() == 4
                        && namedTable(dashboard, "CPU simulation final states").getRowCount() == 7,
                        "history and final states are visible after restart");
                spinner(dashboard, "Benchmark warm-ups").setValue(0);
                spinner(dashboard, "Measured trials").setValue(1);
                button(dashboard, "Run CPU benchmark").doClick(0);
                return null;
            });
            await(() -> hasLabel(dashboard, "20 verified CPU timing series."));
            Path csv = directory.resolve("measured CPU trials.csv");
            onEdt(() -> {
                require(namedTable(dashboard, "CPU step benchmark timing").getRowCount() == 7
                        && namedTable(dashboard, "CPU scenario scheduling benchmarks").getRowCount() == 13,
                        "step and scheduling tables stay separate");
                dashboard.exportBenchmark(csv);
                return null;
            });
            await(() -> hasLabel(dashboard, "CPU benchmark CSV exported."));
            require(CsvReader.read(csv).size() == 21, "CPU workflow exports every verified trial");
        } finally {
            cleanWorkspace(directory);
            onEdt(() -> {
                window.dispose();
                return null;
            });
        }
    }

    private static void checkFailureRecovery() throws Exception {
        Path directory = Files.createTempDirectory("CyberShield missing CUDA (test) ");
        try {
            var paths = prepareWorkspace(directory, false);
            var workspace = onEdt(() -> new CudaSimulationPanel(paths));
            var run = onEdt(() -> {
                var computers = spinner(workspace, "Computers");
                var editor = ((JSpinner.NumberEditor) computers.getEditor()).getTextField();
                editor.setText("100xyz");
                var control = button(workspace, "Run CUDA");
                control.doClick(0);
                require(control.isEnabled() && hasLabel(workspace, "Computer count must be a whole number"),
                        "invalid input rejected before execution");
                editor.setText("3");
                control.doClick(0);
                return control;
            });
            await(() -> run.isEnabled());
            onEdt(() -> {
                require(hasLabel(workspace, "CudaContainment.exe is unavailable. Build it with"),
                        "missing executable gives an actionable message after valid input");
                require(namedTable(workspace, "CUDA scenario results").getRowCount() == 0,
                        "failed execution must not publish results");
                require(!button(workspace, "Cancel").isEnabled(), "cancel disabled after a failed check");
                return null;
            });
        } finally {
            cleanWorkspace(directory);
        }
    }

    private static ProjectPaths prepareWorkspace(Path directory, boolean includeBenchmark) throws Exception {
        var project = ProjectPaths.discover().getProjectRoot();
        var files = new java.util.ArrayList<>(List.of("src/cybershield/CyberShieldGUI.java",
                "cuda/CudaContainment.cu", "scripts/build-cuda.cmd"));
        if (includeBenchmark) {
            files.addAll(List.of("out/CudaContainment.exe", "scripts/benchmark-cuda.ps1"));
        }
        for (String name : files) {
            Path target = directory.resolve(name);
            Files.createDirectories(target.getParent());
            Files.copy(project.resolve(name), target);
        }
        return ProjectPaths.discover(directory);
    }

    private static void cleanWorkspace(Path directory) throws Exception {
        try (var paths = Files.walk(directory)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(path);
            }
        }
    }

    private static JSpinner spinner(Container parent, String label) {
        return (JSpinner) find(parent, JLabel.class, candidate -> label.equals(candidate.getText())).getLabelFor();
    }

    private static boolean hasLabel(Container parent, String prefix) {
        return locate(parent, JLabel.class, label -> label.getText() != null && label.getText().startsWith(prefix)) != null;
    }

    private static Component tab(JTabbedPane tabs, String title) {
        int index = tabs.indexOfTab(title);
        require(index >= 0, "missing tab " + title);
        return tabs.getComponentAt(index);
    }

    private static List<List<Object>> tableValues(JTable table) {
        var rows = new java.util.ArrayList<List<Object>>();
        for (int row = 0; row < table.getRowCount(); row++) {
            var values = new java.util.ArrayList<Object>();
            for (int column = 0; column < table.getColumnCount(); column++) {
                values.add(table.getValueAt(row, column));
            }
            rows.add(List.copyOf(values));
        }
        return List.copyOf(rows);
    }

    private static JTable namedTable(Container parent, String name) {
        return find(parent, JTable.class, table -> name.equals(table.getAccessibleContext().getAccessibleName()));
    }

    private static JButton button(Container parent, String title) {
        return find(parent, JButton.class, button -> title.equals(button.getText()));
    }

    private static <T extends Component> T find(Container parent, Class<T> type, Predicate<T> matches) {
        T match = locate(parent, type, matches);
        require(match != null, "missing " + type.getSimpleName());
        return match;
    }

    private static <T extends Component> T locate(Container parent, Class<T> type, Predicate<T> matches) {
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child) && matches.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container container) {
                T match = locate(container, type, matches);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        do {
            if (onEdt(condition)) {
                return;
            }
            Thread.sleep(20);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Timed out waiting for CUDA application update.");
    }

    private static <T> T onEdt(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
