package cybershield;

import java.awt.Color;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.HashSet;
import java.util.Locale;
import javax.swing.JTable;
import javax.swing.JProgressBar;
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
        TOTAL("GPU total (ms)", Double.class),
        SPEEDUP("CPU / GPU speedup", Double.class),
        BLOCKS("GPU blocks", Integer.class),
        CONFIGURED("Configured threads", Integer.class),
        ACTIVE("Active threads", Integer.class),
        UNUSED("Unused threads", Integer.class),
        WINNER("Lowest measured GPU timing", String.class);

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
            getColumnModel().getColumn(column.ordinal()).setPreferredWidth(column.type == String.class ? 200 : column.type == Double.class ? 145 : 105);
        }
        var number = new DefaultTableCellRenderer();
        setDefaultRenderer(Double.class, (table, value, selected, focus, row, column) ->
                number.getTableCellRendererComponent(table, String.format(Locale.ROOT, "%.6g", value),
                        selected, focus, row, column));
        addChart(Column.SPREAD, DesktopAppearance.SERIES_ONE, "%.6g");
        addChart(Column.TOTAL, DesktopAppearance.SERIES_TWO, "%.6g");
        addChart(Column.SPEEDUP, DesktopAppearance.SERIES_THREE, "%.4f×");
    }

    void showResult(List<CudaBenchmarkSummary> summaries, List<CudaBlockSweepResult.LaunchGeometry> launches) {
        sweepModel.update(summaries, launches);
    }

    private void addChart(Column column, Color color, String format) {
        var bar = new JProgressBar(0, 1000);
        bar.setForeground(color);
        bar.setStringPainted(true);
        getColumnModel().getColumn(column.ordinal()).setCellRenderer((table, value, selected, focus, row, index) -> {
            int modelRow = table.convertRowIndexToModel(row);
            double measurement = (double) value;
            double maximum = sweepModel.maximum(column, modelRow);
            bar.setValue(maximum == 0 ? 0 : (int) Math.round(1000 * (measurement / maximum)));
            bar.setString(String.format(Locale.ROOT, format, measurement));
            bar.setBackground(selected ? table.getSelectionBackground() : table.getBackground());
            return bar;
        });
    }

    private static final class SweepTableModel extends AbstractTableModel {
        private static final Column[] COLUMNS = Column.values();
        private List<CudaBenchmarkSummary> summaries = List.of();
        private List<CudaBlockSweepResult.LaunchGeometry> launches = List.of();
        private final Set<Integer> fastestTotal = new HashSet<>();
        private final Set<Integer> fastestSpread = new HashSet<>();
        private final Map<CudaBlockTimingComparison.Chain, EnumMap<Column, Double>> scales = new HashMap<>();

        void update(List<CudaBenchmarkSummary> values, List<CudaBlockSweepResult.LaunchGeometry> geometry) {
            summaries = List.copyOf(values);
            launches = List.copyOf(geometry);
            scales.clear();
            for (var value : summaries) {
                var scale = scales.computeIfAbsent(chain(value), ignored -> new EnumMap<>(Column.class));
                scale.merge(Column.SPREAD, value.gpuSpread().median(), Math::max);
                scale.merge(Column.TOTAL, value.gpuTotal().median(), Math::max);
                scale.merge(Column.SPEEDUP, Math.max(1, value.medianBasedSpeedup()), Math::max);
            }
            updateLeaders();
            fireTableDataChanged();
        }

        private void updateLeaders() {
            fastestTotal.clear();
            fastestSpread.clear();
            for (var comparison : CudaBlockTimingComparison.group(summaries)) {
                var totalBlocks = comparison.fastestGpuTotalBlocks();
                var spreadBlocks = comparison.fastestGpuPropagationBlocks();
                for (var candidate : comparison.rankedByGpuTotal()) {
                    if (totalBlocks.contains(candidate.workload().blockSize())) {
                        fastestTotal.add(candidate.configurationId());
                    }
                    if (spreadBlocks.contains(candidate.workload().blockSize())) {
                        fastestSpread.add(candidate.configurationId());
                    }
                }
            }
        }

        private String leader(int configurationId) {
            if (fastestTotal.contains(configurationId)) {
                return fastestSpread.contains(configurationId) ? "Total and propagation" : "Total";
            }
            return fastestSpread.contains(configurationId) ? "Propagation" : "";
        }

        double maximum(Column column, int row) {
            return scales.get(chain(summaries.get(row))).get(column);
        }

        private static CudaBlockTimingComparison.Chain chain(CudaBenchmarkSummary summary) {
            return new CudaBlockTimingComparison.Chain(summary.workload().computers(), summary.workload().steps());
        }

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
                case SPEEDUP -> summary.medianBasedSpeedup();
                case BLOCKS -> launches.get(row).blocks();
                case CONFIGURED -> launches.get(row).configuredThreads();
                case ACTIVE -> launches.get(row).activeThreads();
                case UNUSED -> launches.get(row).unusedThreads();
                case WINNER -> leader(summary.configurationId());
            };
        }
    }
}
