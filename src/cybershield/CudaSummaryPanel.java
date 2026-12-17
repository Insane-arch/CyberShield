package cybershield;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.ListSelectionModel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

final class CudaSummaryPanel extends JPanel {
    private final SummaryTableModel model = new SummaryTableModel();
    private final JTable table = new JTable(model);
    private final JComboBox<CudaBenchmarkSummary.Metric> measurement =
            new JComboBox<>(CudaBenchmarkSummary.Metric.values());
    private final JLabel status = new JLabel("Open a summary CSV or run a benchmark.");
    private SwingWorker<List<CudaBenchmarkSummary>, Void> importer;

    CudaSummaryPanel() {
        super(new BorderLayout());
        var controls = new JPanel(new FlowLayout(FlowLayout.LEADING));
        var open = new JButton("Open summary CSV");
        open.addActionListener(event -> chooseCsv());
        controls.add(open);
        measurement.getAccessibleContext().setAccessibleName("Benchmark measurement");
        measurement.addActionListener(event -> {
            model.metric = (CudaBenchmarkSummary.Metric) measurement.getSelectedItem();
            model.refreshMeasurement();
        });
        controls.add(measurement);
        var compare = new JButton("Compare selected");
        compare.setEnabled(false);
        compare.setToolTipText("Select two rows with the same computer and step counts.");
        compare.addActionListener(event -> compareSelection());
        table.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
        table.getSelectionModel().addListSelectionListener(event ->
                compare.setEnabled(table.getSelectedRowCount() == 2));
        controls.add(compare);
        controls.add(status);
        add(controls, BorderLayout.NORTH);

        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.setAutoCreateRowSorter(true);
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName("CUDA benchmark statistical summary");
        for (int index = 0; index < table.getColumnCount(); index++) {
            table.getColumnModel().getColumn(index).setPreferredWidth(index == 11 ? 150 : 90);
        }
        var renderer = new DefaultTableCellRenderer();
        table.setDefaultRenderer(Double.class, (grid, value, selected, focus, row, column) ->
                renderer.getTableCellRendererComponent(grid, String.format(Locale.ROOT, "%.6g", value),
                        selected, focus, row, column));
        var deviation = new JProgressBar(0, 1000);
        deviation.setForeground(DesktopAppearance.SERIES_ONE);
        deviation.setStringPainted(true);
        table.getColumnModel().getColumn(10).setCellRenderer((grid, value, selected, focus, row, column) -> {
            double standardDeviation = (double) value;
            deviation.setValue(model.largestDeviation == 0 ? 0
                    : (int) Math.round(1000 * (standardDeviation / model.largestDeviation)));
            deviation.setString(String.format(Locale.ROOT, "%.6g", standardDeviation));
            deviation.setBackground(selected ? grid.getSelectionBackground() : grid.getBackground());
            return deviation;
        });
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    void showSummaries(List<CudaBenchmarkSummary> summaries) {
        model.summaries = List.copyOf(summaries);
        model.refreshMeasurement();
    }

    private void compareSelection() {
        int[] selected = table.getSelectedRows();
        if (selected.length != 2) {
            return;
        }
        var first = model.summaries.get(table.convertRowIndexToModel(selected[0]));
        var second = model.summaries.get(table.convertRowIndexToModel(selected[1]));
        try {
            var comparison = CudaSummaryComparison.compare(first, second, model.metric);
            String ratio = comparison.ratio().isPresent()
                    ? String.format(Locale.ROOT, "%.6g×", comparison.ratio().getAsDouble()) : "Unavailable";
            String message = String.format(Locale.ROOT,
                    "%s%nConfiguration %d median: %.6g%nConfiguration %d median: %.6g%n"
                            + "Second minus first: %+.6g%nFirst divided by second: %s",
                    model.metric, first.configurationId(), comparison.firstMedian(), second.configurationId(),
                    comparison.secondMedian(), comparison.difference(), ratio);
            JOptionPane.showMessageDialog(this, message, "Benchmark comparison", JOptionPane.INFORMATION_MESSAGE);
        } catch (IllegalArgumentException failure) {
            status.setText(failure.getMessage());
        }
    }

    private void chooseCsv() {
        var chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("CyberShield summary CSV", "csv"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            openCsv(chooser.getSelectedFile().toPath());
        }
    }

    void openCsv(Path path) {
        if (importer != null) {
            importer.cancel(true);
        }
        status.setText("Reading " + path.getFileName() + "...");
        importer = new SwingWorker<>() {
            @Override protected List<CudaBenchmarkSummary> doInBackground() throws Exception {
                return CudaBenchmarkSummaryCsv.read(path);
            }

            @Override protected void done() {
                if (importer != this) {
                    return;
                }
                importer = null;
                try {
                    var summaries = get();
                    showSummaries(summaries);
                    status.setText(summaries.size() + " configurations from " + path.getFileName());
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

    private static final class SummaryTableModel extends AbstractTableModel {
        private static final String[] HEADERS = {"Configuration", "Computers", "Steps", "Block size",
                "Warm-ups", "Trials", "Minimum", "Maximum", "Mean", "Median", "Std dev",
                "Median-based speedup", "Winner"};
        private List<CudaBenchmarkSummary> summaries = List.of();
        private CudaBenchmarkSummary.Metric metric = CudaBenchmarkSummary.Metric.CPU;
        private double largestDeviation;

        void refreshMeasurement() {
            largestDeviation = summaries.stream().mapToDouble(summary -> summary.statistics(metric)
                    .standardDeviation()).max().orElse(0);
            fireTableDataChanged();
        }

        @Override public int getRowCount() { return summaries.size(); }
        @Override public int getColumnCount() { return HEADERS.length; }
        @Override public String getColumnName(int column) { return HEADERS[column]; }
        @Override public Class<?> getColumnClass(int column) {
            if (column < 6) {
                return Integer.class;
            }
            return column == 12 ? String.class : Double.class;
        }

        @Override public Object getValueAt(int row, int column) {
            var summary = summaries.get(row);
            var statistics = summary.statistics(metric);
            return switch (column) {
                case 0 -> summary.configurationId();
                case 1 -> summary.workload().computers();
                case 2 -> summary.workload().steps();
                case 3 -> summary.workload().blockSize();
                case 4 -> summary.warmups();
                case 5 -> summary.trials();
                case 6 -> statistics.minimum();
                case 7 -> statistics.maximum();
                case 8 -> statistics.mean();
                case 9 -> statistics.median();
                case 10 -> statistics.standardDeviation();
                case 11 -> summary.medianBasedSpeedup();
                case 12 -> summary.winner().name();
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
