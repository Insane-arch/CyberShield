package cybershield;

import java.awt.Color;
import java.util.List;
import java.util.Locale;
import javax.swing.JProgressBar;
import javax.swing.JLabel;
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
        addChart(3, DesktopAppearance.SERIES_ONE, "%.6f");
        addChart(4, DesktopAppearance.SERIES_TWO, "%.4f×");
        addChart(5, DesktopAppearance.SERIES_THREE, "%.2f%%");
    }

    void showResult(CpuBenchmarkResult result, CpuTimingSeries.Kind kind) {
        timing.update(result.rows().stream().filter(row -> row.series().kind() == kind).toList());
    }

    private void addChart(int column, Color color, String format) {
        var bar = new JProgressBar(0, 1000);
        bar.setStringPainted(true);
        bar.setForeground(color);
        getColumnModel().getColumn(column).setCellRenderer((table, value, selected, focus, row, index) -> {
            if (value == null) {
                return new JLabel("Unavailable");
            }
            double measured = (Double) value;
            double maximum = timing.maximum(column);
            bar.setValue(maximum == 0 ? 0 : (int) Math.round(1000 * (measured / maximum)));
            bar.setString(String.format(Locale.ROOT, format, measured));
            bar.setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            return bar;
        });
    }

    private static final class TimingModel extends AbstractTableModel {
        private static final String[] HEADERS = {"Execution mode", "Workers", "Trials", "Median (ms)", "Speedup", "Efficiency"};
        private List<CpuBenchmarkResult.Row> rows = List.of();
        private double maximum;
        private double speedupMaximum;
        private double efficiencyMaximum;

        void update(List<CpuBenchmarkResult.Row> values) {
            rows = List.copyOf(values);
            maximum = rows.stream().mapToDouble(row -> row.medianNanos() / 1_000_000.0).max().orElse(0);
            speedupMaximum = Math.max(1, rows.stream().mapToDouble(row -> row.speedup().orElse(0)).max().orElse(0));
            efficiencyMaximum = Math.max(100, rows.stream()
                    .mapToDouble(row -> row.efficiencyPercent().orElse(0)).max().orElse(0));
            fireTableDataChanged();
        }

        double maximum(int column) {
            return switch (column) {
                case 4 -> speedupMaximum;
                case 5 -> efficiencyMaximum;
                default -> maximum;
            };
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return HEADERS.length; }
        @Override public String getColumnName(int column) { return HEADERS[column]; }
        @Override public Class<?> getColumnClass(int column) {
            return column == 0 ? String.class : column >= 3 ? Double.class : Integer.class;
        }

        @Override public Object getValueAt(int index, int column) {
            var row = rows.get(index);
            return switch (column) {
                case 0 -> row.series().mode();
                case 1 -> row.series().workers();
                case 2 -> row.series().elapsedNanos().size();
                case 3 -> row.medianNanos() / 1_000_000.0;
                case 4 -> row.speedup().isPresent() ? row.speedup().getAsDouble() : null;
                case 5 -> row.efficiencyPercent().isPresent() ? row.efficiencyPercent().getAsDouble() : null;
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
