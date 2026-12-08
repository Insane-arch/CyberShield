package cybershield;

import java.awt.Component;
import java.awt.Container;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.stream.Stream;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

public final class ComparisonIntegrationChecks {
    private ComparisonIntegrationChecks() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 0 && args.length != 2) {
            throw new IllegalArgumentException("Supply both the built CUDA fixture root and the collaborator classes, or neither.");
        }
        verifyDashboard();
        if (args.length == 2) {
            runAll(Path.of(args[0]), Path.of(args[1]));
        }
        System.out.println("Comparison integration checks passed.");
    }

    static ComparisonRun runAll(Path nativeRoot, Path classes) throws Exception {
        var paths = ProjectPaths.discover(nativeRoot);
        var ports = DistributedIntegrationChecks.reserveEndpoints();
        var tcp = new DistributedConfiguration(classes, ports, 1000, 2000);
        var mpi = new MpjConfiguration(classes, 3, MpjConfiguration.DEFAULT_TIMEOUT);
        var workload = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 100, 99, 4);
        var request = new ComparisonRequest(workload, EnumSet.allOf(ComparisonMode.class), 4, 128, tcp, true, mpi);
        var run = new ComparisonService(() -> paths).run(request, ignored -> {});
        require(run.rows().size() == ComparisonMode.values().length && run.rows().stream().allMatch(ComparisonRun.Row::verified),
                "All seven modes must verify. " + run.rows().stream().map(ComparisonRun.Row::failure).toList());
        for (var row : run.rows()) {
            var counts = row.result().tasks().stream().map(ComparisonResult.Task::compromised).toList();
            require(counts.equals(List.of(100, 1, 50, 100, 1, 50, 100, 1, 50, 100, 1, 50)), "Identical task totals");
            var scope = ComparisonResultTable.inScope(row.mode(), ComparisonTiming.COMPUTE)
                    ? ComparisonTiming.COMPUTE : ComparisonTiming.PROCESS;
            require(ComparisonMetrics.from(run.reference(), row.result(), row.correctness(), scope).speedup().isPresent(),
                    "Matched timing scope for " + row.mode());
        }
        return run;
    }

    private static void verifyDashboard() throws Exception {
        ComparisonDashboardPanel[] dashboard = new ComparisonDashboardPanel[1];
        SwingUtilities.invokeAndWait(() -> {
            dashboard[0] = new ComparisonDashboardPanel(new DistributedDashboardPanel());
            button(dashboard[0], "Run comparison").doClick(0);
        });
        await(() -> components(dashboard[0]).filter(JTable.class::isInstance).map(JTable.class::cast)
                .anyMatch(table -> table.getAccessibleContext().getAccessibleName().equals("Computation comparison results")
                        && table.getRowCount() == 4));
        SwingUtilities.invokeAndWait(() -> {
            button(dashboard[0], "Run comparison").doClick(0);
            button(dashboard[0], "Cancel comparison").doClick(0);
        });
        await(() -> components(dashboard[0]).filter(JLabel.class::isInstance).map(JLabel.class::cast)
                .anyMatch(label -> label.getText().equals("Comparison cancelled.")));
        SwingUtilities.invokeAndWait(() -> button(dashboard[0], "Run comparison").doClick(0));
        await(() -> button(dashboard[0], "Run comparison").isEnabled()
                && components(dashboard[0]).filter(JTable.class::isInstance).map(JTable.class::cast)
                .anyMatch(table -> table.getRowCount() == 4));

        var workload = new ComparisonWorkload(CpuWorkload.Topology.CHAIN, 8, 2, 1);
        var request = new ComparisonRequest(workload, Set.of(ComparisonMode.CUDA_GPU, ComparisonMode.THREAD_POOL_CPU),
                2, 128, null, false, null);
        var result = new ComparisonService(() -> { throw new IllegalStateException("CUDA unavailable"); }).run(request, ignored -> {});
        require(result.rows().get(1).verified() && result.rows().get(2).failure().equals("CUDA unavailable"),
                "One mode failure preserves independently verified modes");
    }

    private static JButton button(Container root, String name) {
        return components(root).filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(button -> button.getText().equals(name)).findFirst().orElseThrow();
    }

    private static Stream<Component> components(Component component) {
        Stream<Component> nested = component instanceof Container parent
                ? Stream.of(parent.getComponents()).flatMap(ComparisonIntegrationChecks::components) : Stream.empty();
        return Stream.concat(Stream.of(component), nested);
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
        var complete = new AtomicBoolean();
        do {
            SwingUtilities.invokeAndWait(() -> complete.set(condition.getAsBoolean()));
            if (complete.get()) {
                return;
            }
            Thread.sleep(25);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Timed out waiting for comparison dashboard.");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
