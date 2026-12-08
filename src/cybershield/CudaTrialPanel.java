package cybershield;

import java.awt.BorderLayout;
import java.util.List;
import java.util.Locale;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

final class CudaTrialPanel extends JPanel {
    private final TrialTableModel model = new TrialTableModel();
    private final JTable table = new JTable(model);

    CudaTrialPanel() {
        super(new BorderLayout());
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName("Measured CUDA benchmark trials");
        var renderer = new DefaultTableCellRenderer();
        table.setDefaultRenderer(Double.class, (grid, value, selected, focus, row, column) ->
                renderer.getTableCellRendererComponent(grid, String.format(Locale.ROOT,
                        grid.convertColumnIndexToModel(column) == 8 ? "%.4fx" : "%.6f", value),
                        selected, focus, row, column));
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    void showTrials(List<CudaBenchmarkTrial> trials) {
        model.trials = List.copyOf(trials);
        model.fireTableDataChanged();
    }

    private static final class TrialTableModel extends AbstractTableModel {
        private static final String[] HEADERS = {"Configuration", "Computers", "Steps", "Block size",
                "Trial", "CPU (ms)", "GPU spread (ms)", "GPU total (ms)", "Speedup", "Correctness"};
        private List<CudaBenchmarkTrial> trials = List.of();

        @Override public int getRowCount() { return trials.size(); }
        @Override public int getColumnCount() { return HEADERS.length; }
        @Override public String getColumnName(int column) { return HEADERS[column]; }
        @Override public Class<?> getColumnClass(int column) {
            if (column < 5) {
                return Integer.class;
            }
            return column == 9 ? String.class : Double.class;
        }

        @Override public Object getValueAt(int rowIndex, int column) {
            var trial = trials.get(rowIndex);
            return switch (column) {
                case 0 -> trial.configurationId();
                case 1 -> trial.workload().computers();
                case 2 -> trial.workload().steps();
                case 3 -> trial.workload().blockSize();
                case 4 -> trial.trialNumber();
                case 5 -> trial.cpuMilliseconds();
                case 6 -> trial.gpuSpreadMilliseconds();
                case 7 -> trial.gpuTotalMilliseconds();
                case 8 -> trial.speedup();
                case 9 -> "PASS";
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
