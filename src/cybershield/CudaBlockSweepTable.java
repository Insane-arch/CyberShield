package cybershield;

import java.util.List;
import java.util.Locale;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

final class CudaBlockSweepTable extends JTable {
    private enum Column {
        COMPUTERS("Computers", Integer.class),
        STEPS("Steps", Integer.class),
        THREADS("Threads per block", Integer.class),
        TRIALS("Trials", Integer.class),
        CPU("CPU median (ms)", Double.class),
        SPREAD("GPU propagation (ms)", Double.class),
        TOTAL("GPU total (ms)", Double.class);

        private final String title;
        private final Class<?> type;

        Column(String title, Class<?> type) {
            this.title = title;
            this.type = type;
        }
    }

    private final SweepTableModel sweepModel = new SweepTableModel();

    CudaBlockSweepTable() {
        setModel(sweepModel);
        setAutoCreateRowSorter(true);
        setAutoResizeMode(AUTO_RESIZE_OFF);
        setFillsViewportHeight(true);
        getAccessibleContext().setAccessibleName("CUDA block-size sweep results");
        for (var column : Column.values()) {
            getColumnModel().getColumn(column.ordinal()).setPreferredWidth(column.type == Double.class ? 145 : 100);
        }
        var number = new DefaultTableCellRenderer();
        setDefaultRenderer(Double.class, (table, value, selected, focus, row, column) ->
                number.getTableCellRendererComponent(table, String.format(Locale.ROOT, "%.6g", value),
                        selected, focus, row, column));
    }

    void showSummaries(List<CudaBenchmarkSummary> summaries) {
        sweepModel.summaries = List.copyOf(summaries);
        sweepModel.fireTableDataChanged();
    }

    private static final class SweepTableModel extends AbstractTableModel {
        private static final Column[] COLUMNS = Column.values();
        private List<CudaBenchmarkSummary> summaries = List.of();

        @Override public int getRowCount() { return summaries.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column].title; }
        @Override public Class<?> getColumnClass(int column) { return COLUMNS[column].type; }

        @Override public Object getValueAt(int row, int column) {
            var summary = summaries.get(row);
            return switch (COLUMNS[column]) {
                case COMPUTERS -> summary.workload().computers();
                case STEPS -> summary.workload().steps();
                case THREADS -> summary.workload().blockSize();
                case TRIALS -> summary.trials();
                case CPU -> summary.cpu().median();
                case SPREAD -> summary.gpuSpread().median();
                case TOTAL -> summary.gpuTotal().median();
            };
        }
    }
}
