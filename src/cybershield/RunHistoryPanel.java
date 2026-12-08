package cybershield;

import java.awt.BorderLayout;
import java.util.List;
import java.util.Set;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

final class RunHistoryPanel extends JPanel {
    private final HistoryTable simulations = new HistoryTable("Simulation history", Set.of(HistoryRecord.Kind.SIMULATION));
    private final HistoryTable benchmarks = new HistoryTable("Benchmark and comparison history",
            Set.of(HistoryRecord.Kind.BENCHMARK, HistoryRecord.Kind.COMPARISON));
    private final JTabbedPane views = new JTabbedPane();

    RunHistoryPanel() {
        super(new BorderLayout(8, 8));
        views.addTab("Simulations", simulations);
        views.addTab("Benchmarks and comparisons", benchmarks);
        add(views, BorderLayout.CENTER);
    }

    void display(List<HistoryRecord> records) {
        simulations.show(records);
        benchmarks.show(records);
    }
}
