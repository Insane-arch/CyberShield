package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.Color;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.function.ToDoubleFunction;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

final class CudaOptimizationPanel extends JPanel {
    private final JLabel status = new JLabel("Select two summary CSVs or open a comparison CSV.");
    private final ComparisonTableModel model = new ComparisonTableModel();
    private final JTable table = new JTable(model);
    private Path baseline;
    private Path optimized;
    private SwingWorker<List<CudaOptimizationComparison>, Void> importer;

    CudaOptimizationPanel() {
        super(new BorderLayout());
        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING));
        var baselineButton = new JButton("Baseline summary CSV");
        baselineButton.addActionListener(event -> chooseCsv().ifPresent(path -> {
            baseline = path;
            baselineButton.setToolTipText(path.toString());
            openSummaries();
        }));
        controls.add(baselineButton);
        var optimizedButton = new JButton("Optimized summary CSV");
        optimizedButton.addActionListener(event -> chooseCsv().ifPresent(path -> {
            optimized = path;
            optimizedButton.setToolTipText(path.toString());
            openSummaries();
        }));
        controls.add(optimizedButton);
        var comparisonButton = new JButton("Open comparison CSV");
        comparisonButton.addActionListener(event -> chooseCsv().ifPresent(this::openComparison));
        controls.add(comparisonButton);
        var metrics = new JComboBox<>(Metric.values());
        metrics.getAccessibleContext().setAccessibleName("Optimization comparison measure");
        metrics.addActionListener(event -> {
            model.metric = (Metric) metrics.getSelectedItem();
            model.refresh();
        });
        controls.add(metrics);
        add(controls, BorderLayout.NORTH);

        table.setFillsViewportHeight(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setAutoCreateRowSorter(true);
        for (int column = 0; column < table.getColumnCount(); column++) {
            table.getColumnModel().getColumn(column).setPreferredWidth(column < 4 ? 90 : 155);
        }
        var numeric = new DefaultTableCellRenderer();
        table.setDefaultRenderer(Double.class, (grid, value, selected, focus, row, column) -> {
            int metric = grid.convertColumnIndexToModel(column);
            String format = switch (metric) {
                case 6, 8 -> "%+.2f%%";
                case 7 -> "%+.6f";
                case 9 -> "%.4f×";
                default -> "%.6g";
            };
            return numeric.getTableCellRendererComponent(grid, String.format(Locale.ROOT, format, value),
                    selected, focus, row, column);
        });
        var baselineBar = createBar(DesktopAppearance.SERIES_ONE);
        var optimizedBar = createBar(DesktopAppearance.SERIES_TWO);
        table.getColumnModel().getColumn(4).setCellRenderer((grid, value, selected, focus, row, column) ->
                renderBar(baselineBar, (double) value, selected ? grid.getSelectionBackground() : grid.getBackground()));
        table.getColumnModel().getColumn(5).setCellRenderer((grid, value, selected, focus, row, column) ->
                renderBar(optimizedBar, (double) value, selected ? grid.getSelectionBackground() : grid.getBackground()));
        table.getAccessibleContext().setAccessibleName("CUDA optimization comparison");
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    void showComparisons(List<CudaOptimizationComparison> comparisons) {
        model.rows = List.copyOf(comparisons);
        model.refresh();
    }

    void openComparison(Path path) {
        load(path.getFileName().toString(), () -> CudaOptimizationCsv.read(path));
    }

    private void openSummaries() {
        if (baseline == null) {
            status.setText("Select the baseline summary for " + optimized.getFileName() + ".");
        } else if (optimized == null) {
            status.setText("Select the optimized summary for " + baseline.getFileName() + ".");
        } else {
            Path first = baseline;
            Path second = optimized;
            load(first.getFileName() + " → " + second.getFileName(), () ->
                    CudaOptimizationComparison.compareSummaries(
                            CudaBenchmarkSummaryCsv.read(first), CudaBenchmarkSummaryCsv.read(second)));
        }
    }

    private Optional<Path> chooseCsv() {
        var chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("CyberShield benchmark CSV", "csv"));
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return Optional.empty();
        }
        return Optional.of(chooser.getSelectedFile().toPath());
    }

    private void load(String source, Callable<List<CudaOptimizationComparison>> reader) {
        if (importer != null) {
            importer.cancel(true);
        }
        showComparisons(List.of());
        status.setText("Reading " + source + "...");
        importer = new SwingWorker<>() {
            @Override protected List<CudaOptimizationComparison> doInBackground() throws Exception {
                return reader.call();
            }

            @Override protected void done() {
                if (importer != this) {
                    return;
                }
                importer = null;
                try {
                    var comparisons = get();
                    showComparisons(comparisons);
                    status.setText(comparisons.size() + " configurations from " + source);
                } catch (ExecutionException failure) {
                    status.setText(failure.getCause().getMessage());
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    status.setText("CSV import interrupted.");
                }
            }
        };
        importer.execute();
    }

    private static JProgressBar createBar(Color color) {
        var bar = new JProgressBar(0, 1000);
        bar.setForeground(color);
        bar.setStringPainted(true);
        return bar;
    }

    private JProgressBar renderBar(JProgressBar bar, double value, Color background) {
        bar.setValue(model.maximum == 0 ? 0 : (int) Math.round(1000 * (value / model.maximum)));
        bar.setString(String.format(Locale.ROOT, "%.6g", value));
        bar.setBackground(background);
        return bar;
    }

    private enum Metric {
        GPU_TOTAL("GPU total median (ms)", CudaOptimizationComparison.Measurement::gpuTotalMedianMs),
        GPU_SPREAD("GPU propagation median (ms)", CudaOptimizationComparison.Measurement::gpuSpreadMedianMs),
        CPU("CPU median (ms)", CudaOptimizationComparison.Measurement::cpuMedianMs),
        GPU_DEVIATION("GPU total standard deviation (ms)", CudaOptimizationComparison.Measurement::gpuTotalStdDevMs),
        SPEEDUP("Median-based speedup (×)", CudaOptimizationComparison.Measurement::medianBasedSpeedup);

        private final String label;
        private final ToDoubleFunction<CudaOptimizationComparison.Measurement> read;

        Metric(String label, ToDoubleFunction<CudaOptimizationComparison.Measurement> read) {
            this.label = label;
            this.read = read;
        }

        @Override public String toString() {
            return label;
        }
    }

    private static final class ComparisonTableModel extends AbstractTableModel {
        private static final String[] HEADERS = {"Configuration", "Computers", "Steps", "Block size",
                "Baseline", "Optimized", "GPU spread reduction", "GPU total time saved (ms)",
                "GPU total reduction", "GPU acceleration", "Observed GPU status"};
        private List<CudaOptimizationComparison> rows = List.of();
        private Metric metric = Metric.GPU_TOTAL;
        private double maximum;

        void refresh() {
            maximum = rows.stream().mapToDouble(row -> Math.max(metric.read.applyAsDouble(row.baseline()),
                    metric.read.applyAsDouble(row.optimized()))).max().orElse(0);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return HEADERS.length; }
        @Override public String getColumnName(int column) { return HEADERS[column]; }
        @Override public Class<?> getColumnClass(int column) {
            if (column < 4) {
                return Integer.class;
            }
            return column == 10 ? String.class : Double.class;
        }

        @Override public Object getValueAt(int row, int column) {
            var entry = rows.get(row);
            return switch (column) {
                case 0 -> entry.configurationId();
                case 1 -> entry.workload().computers();
                case 2 -> entry.workload().steps();
                case 3 -> entry.workload().blockSize();
                case 4 -> metric.read.applyAsDouble(entry.baseline());
                case 5 -> metric.read.applyAsDouble(entry.optimized());
                case 6 -> entry.gpuSpreadReductionPercent();
                case 7 -> entry.gpuTotalTimeSavedMs();
                case 8 -> entry.gpuTotalReductionPercent();
                case 9 -> entry.gpuAccelerationFactor();
                case 10 -> entry.status().name();
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
