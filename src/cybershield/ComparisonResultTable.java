package cybershield;

import java.awt.BorderLayout;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

final class ComparisonResultTable extends JPanel {
    private final DefaultTableModel rows = new DefaultTableModel(new String[]{"Mode", "Tasks", "Parallelism", "Compute (ms)", "CUDA total (ms)", "Details"}, 0) {
        @Override public boolean isCellEditable(int row, int column) { return false; }
        @Override public Class<?> getColumnClass(int column) {
            return switch (column) {
                case 1, 2 -> Integer.class;
                case 3, 4 -> Double.class;
                default -> String.class;
            };
        }
    };

    ComparisonResultTable() {
        super(new BorderLayout());
        JTable table = new JTable(rows);
        table.setAutoCreateRowSorter(true);
        table.getAccessibleContext().setAccessibleName("Comparison results");
        table.getColumnModel().getColumn(0).setPreferredWidth(150);
        table.getColumnModel().getColumn(5).setPreferredWidth(240);
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    void clear() {
        rows.setRowCount(0);
    }

    void update(ComparisonRun run, ComparisonTiming scope) {
        clear();
        for (var candidate : run.rows()) {
            var result = candidate.result();
            var measured = result == null ? null : result.timings().get(scope);
            var gpuTotal = result == null ? null : result.timings().get(ComparisonTiming.GPU_TOTAL);
            rows.addRow(new Object[]{candidate.mode().toString(), result == null ? null : result.tasks().size(),
                    result == null || candidate.mode() == ComparisonMode.CUDA_GPU ? null : result.parallelism(),
                    measured == null ? null : scope.milliseconds(measured),
                    gpuTotal == null ? null : ComparisonTiming.GPU_TOTAL.milliseconds(gpuTotal), candidate.failure()});
        }
    }
}
