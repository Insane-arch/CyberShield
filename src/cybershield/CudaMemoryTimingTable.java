package cybershield;

import java.awt.Color;
import java.util.List;
import java.util.Locale;
import javax.swing.JProgressBar;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

final class CudaMemoryTimingTable extends JTable {
    private enum Column {
        COMPUTERS("Computers", Integer.class),
        STEPS("Steps", Integer.class),
        BLOCK_SIZE("Threads per block", Integer.class),
        BEFORE("Baseline median (ms)", Double.class),
        AFTER("Optimized median (ms)", Double.class),
        ACCELERATION("Baseline / optimized (×)", Double.class),
        SAVED("Time saved (ms)", Double.class),
        REDUCTION("Reduction (%)", Double.class),
        BASE_SD("Baseline population SD (ms)", Double.class),
        OPT_SD("Optimized population SD (ms)", Double.class);

        private final String title;
        private final Class<?> type;

        Column(String title, Class<?> type) {
            this.title = title;
            this.type = type;
        }
    }

    private final MemoryTableModel memoryModel = new MemoryTableModel();

    CudaMemoryTimingTable() {
        setModel(memoryModel);
        setAutoCreateRowSorter(true);
        setAutoResizeMode(AUTO_RESIZE_OFF);
        setFillsViewportHeight(true);
        getAccessibleContext().setAccessibleName("CUDA memory timing comparison");
        for (var column : Column.values()) {
            getColumnModel().getColumn(column.ordinal()).setPreferredWidth(column.type == Double.class ? 172 : 118);
        }
        addChart(Column.BEFORE, DesktopAppearance.SERIES_ONE, "%.6g");
        addChart(Column.AFTER, DesktopAppearance.SERIES_TWO, "%.6g");
        addChart(Column.ACCELERATION, DesktopAppearance.SERIES_THREE, "%.4f×");
        addChart(Column.BASE_SD, DesktopAppearance.SERIES_ONE, "%.6g");
        addChart(Column.OPT_SD, DesktopAppearance.SERIES_TWO, "%.6g");
        var numeric = new DefaultTableCellRenderer();
        setDefaultRenderer(Double.class, (table, value, selected, focus, row, column) -> {
            int modelColumn = table.convertColumnIndexToModel(column);
            String format = modelColumn == Column.REDUCTION.ordinal() ? "%+.2f%%" : "%+.6f";
            String shown = value == null ? "Unavailable" : String.format(Locale.ROOT, format, value);
            return numeric.getTableCellRendererComponent(table, shown, selected, focus, row, column);
        });
    }

    void showMetric(List<CudaMemoryComparison> comparisons, CudaMemoryComparison.Metric metric) {
        memoryModel.update(comparisons.stream().filter(row -> row.metric() == metric).toList());
    }

    private void addChart(Column column, Color color, String format) {
        var bar = new JProgressBar(0, 1000);
        bar.setStringPainted(true);
        bar.setForeground(color);
        getColumnModel().getColumn(column.ordinal()).setCellRenderer((table, value, selected, focus, row, index) -> {
            if (value == null) {
                return new JLabel("Unavailable");
            }
            double measurement = (double) value;
            double maximum = switch (column) {
                case ACCELERATION -> memoryModel.accelerationMaximum;
                case BASE_SD, OPT_SD -> memoryModel.deviationMaximum;
                default -> memoryModel.maximum;
            };
            bar.setValue(maximum == 0 ? 0 : (int) Math.round(1000 * (measurement / maximum)));
            bar.setString(String.format(Locale.ROOT, format, measurement));
            bar.setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            if (column == Column.BASE_SD || column == Column.OPT_SD) {
                var data = memoryModel.rows.get(table.convertRowIndexToModel(row));
                var timing = column == Column.BASE_SD ? data.baseline() : data.optimized();
                bar.setToolTipText(String.format(Locale.ROOT, "Range %.6g–%.6g ms across %d trials",
                        timing.minimum(), timing.maximum(), data.workload().trials()));
            }
            return bar;
        });
    }

    private static final class MemoryTableModel extends AbstractTableModel {
        private static final Column[] COLUMNS = Column.values();
        private List<CudaMemoryComparison> rows = List.of();
        private double maximum;
        private double accelerationMaximum;
        private double deviationMaximum;

        void update(List<CudaMemoryComparison> data) {
            rows = List.copyOf(data);
            maximum = rows.stream().mapToDouble(row -> Math.max(row.baseline().median(), row.optimized().median()))
                    .max().orElse(0);
            accelerationMaximum = Math.max(1, rows.stream().mapToDouble(row -> row.acceleration().orElse(0))
                    .max().orElse(0));
            deviationMaximum = rows.stream().mapToDouble(row -> Math.max(row.baseline().populationDeviation(),
                    row.optimized().populationDeviation())).max().orElse(0);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column].title; }
        @Override public Class<?> getColumnClass(int column) { return COLUMNS[column].type; }

        @Override public Object getValueAt(int rowIndex, int column) {
            var row = rows.get(rowIndex);
            var workload = row.workload().simulation();
            return switch (COLUMNS[column]) {
                case COMPUTERS -> workload.computers();
                case STEPS -> workload.steps();
                case BLOCK_SIZE -> workload.blockSize();
                case BEFORE -> row.baseline().median();
                case AFTER -> row.optimized().median();
                case ACCELERATION -> row.acceleration().isPresent() ? row.acceleration().getAsDouble() : null;
                case SAVED -> row.savedMilliseconds();
                case REDUCTION -> row.reductionPercent().isPresent() ? row.reductionPercent().getAsDouble() : null;
                case BASE_SD -> row.baseline().populationDeviation();
                case OPT_SD -> row.optimized().populationDeviation();
            };
        }
    }
}
