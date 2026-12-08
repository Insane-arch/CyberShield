package cybershield;

import java.awt.BorderLayout;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

final class ComparisonResultTable extends JPanel {
    private final JLabel fastest = new JLabel();
    private final ComparisonTiming scope;
    private final DefaultTableModel rows;

    ComparisonResultTable(ComparisonTiming scope) {
        super(new BorderLayout());
        this.scope = scope;
        rows = new DefaultTableModel(columns(scope), 0) {
            @Override public boolean isCellEditable(int row, int column) { return false; }
            @Override public Class<?> getColumnClass(int column) {
                return switch (column) {
                    case 1, 2 -> Integer.class;
                    case 3, 4 -> column == 3 || scope == ComparisonTiming.COMPUTE ? Double.class : String.class;
                    default -> String.class;
                };
            }
        };
        JTable table = new JTable(rows);
        table.setAutoCreateRowSorter(true);
        table.getAccessibleContext().setAccessibleName(scope + " comparison results");
        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(table.getColumnCount() - 1).setPreferredWidth(240);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(fastest, BorderLayout.SOUTH);
    }

    void clear() {
        rows.setRowCount(0);
        fastest.setText("");
    }

    private static String[] columns(ComparisonTiming scope) {
        return scope == ComparisonTiming.PROCESS
                ? new String[]{"Mode", "Tasks", "Workers / ranks", "Process wall (ms)", "Correctness", "Details"}
                : new String[]{"Mode", "Tasks", "Workers", "Compute (ms)", "CUDA total (ms)", "Correctness", "Details"};
    }

    static boolean inScope(ComparisonMode mode, ComparisonTiming scope) {
        boolean collaborative = mode == ComparisonMode.TCP_WORKERS || mode == ComparisonMode.MPI_RANKS;
        return mode == ComparisonMode.SEQUENTIAL_CPU || collaborative == (scope == ComparisonTiming.PROCESS);
    }

    void update(ComparisonRun run) {
        clear();
        var best = ComparisonMetrics.fastest(run, scope);
        var workload = run.request().workload();
        String summary = workload.topology() + " · " + workload.computers() + " computers · " + workload.steps() + " steps";
        fastest.setText(best.isEmpty() ? summary : summary + "   |   Fastest in this run: "
                + String.join(", ", best.stream().map(ComparisonMode::toString).toList()));
        for (var candidate : run.rows()) {
            if (!inScope(candidate.mode(), scope)) {
                continue;
            }
            var result = candidate.result();
            var measured = result == null ? null : result.timings().get(scope);
            var gpuTotal = result == null ? null : result.timings().get(ComparisonTiming.GPU_TOTAL);
            var cells = new java.util.ArrayList<Object>();
            cells.add(candidate.mode().toString());
            cells.add(result == null ? null : result.tasks().size());
            cells.add(result == null || candidate.mode() == ComparisonMode.CUDA_GPU ? null : result.parallelism());
            cells.add(measured == null ? null : scope.milliseconds(measured));
            if (scope == ComparisonTiming.COMPUTE) {
                cells.add(gpuTotal == null ? null : ComparisonTiming.GPU_TOTAL.milliseconds(gpuTotal));
            }
            var correctness = candidate.correctness();
            cells.add(correctness == null ? "Failed" : correctness.level().toString());
            cells.add(correctness != null && !correctness.verified()
                    ? "Tasks " + correctness.mismatchedTasks() : candidate.failure());
            rows.addRow(cells.toArray());
        }
    }
}
