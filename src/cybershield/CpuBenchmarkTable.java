package cybershield;

import java.awt.Color;
import java.util.List;
import java.util.Locale;
import javax.swing.JProgressBar;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;

final class CpuBenchmarkTable extends JTable {
    private final TimingModel timing = new TimingModel();

    CpuBenchmarkTable(String name) {
        setModel(timing);
        setFillsViewportHeight(true);
        setAutoCreateRowSorter(true);
        getAccessibleContext().setAccessibleName(name);
        getColumnModel().getColumn(0).setPreferredWidth(180);
        getColumnModel().getColumn(3).setPreferredWidth(180);
        addChart(3, new Color(47, 91, 159), "%.6f");
    }

    void showResult(CpuBenchmarkResult result, CpuTimingSeries.Kind kind) {
        timing.update(result.rows().stream().filter(row -> row.series().kind() == kind).toList());
    }

    private void addChart(int column, Color color, String format) {
        var bar = new JProgressBar(0, 1000);
        bar.setStringPainted(true);
        bar.setForeground(color);
        getColumnModel().getColumn(column).setCellRenderer((table, value, selected, focus, row, index) -> {
            double measured = (Double) value;
            bar.setValue(timing.maximum == 0 ? 0 : (int) Math.round(1000 * (measured / timing.maximum)));
            bar.setString(String.format(Locale.ROOT, format, measured));
            bar.setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            return bar;
        });
    }

    private static final class TimingModel extends AbstractTableModel {
        private static final String[] HEADERS = {"Execution mode", "Workers", "Trials", "Median (ms)"};
        private List<CpuBenchmarkResult.Row> rows = List.of();
        private double maximum;

        void update(List<CpuBenchmarkResult.Row> values) {
            rows = List.copyOf(values);
            maximum = rows.stream().mapToDouble(row -> row.medianNanos() / 1_000_000.0).max().orElse(0);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return HEADERS.length; }
        @Override public String getColumnName(int column) { return HEADERS[column]; }
        @Override public Class<?> getColumnClass(int column) {
            return column == 0 ? String.class : column == 3 ? Double.class : Integer.class;
        }

        @Override public Object getValueAt(int index, int column) {
            var row = rows.get(index);
            return switch (column) {
                case 0 -> row.series().mode();
                case 1 -> row.series().workers();
                case 2 -> row.series().elapsedNanos().size();
                case 3 -> row.medianNanos() / 1_000_000.0;
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
