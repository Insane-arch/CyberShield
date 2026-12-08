package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.AbstractTableModel;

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
        add(controls, BorderLayout.NORTH);

        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName("CUDA optimization comparison");
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
    }

    void showComparisons(List<CudaOptimizationComparison> comparisons) {
        model.rows = List.copyOf(comparisons);
        model.fireTableDataChanged();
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

    private static final class ComparisonTableModel extends AbstractTableModel {
        private static final String[] HEADERS = {"Configuration", "Computers", "Steps", "Block size"};
        private List<CudaOptimizationComparison> rows = List.of();

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return HEADERS.length; }
        @Override public String getColumnName(int column) { return HEADERS[column]; }
        @Override public Class<?> getColumnClass(int column) { return Integer.class; }

        @Override public Object getValueAt(int row, int column) {
            var entry = rows.get(row);
            return switch (column) {
                case 0 -> entry.configurationId();
                case 1 -> entry.workload().computers();
                case 2 -> entry.workload().steps();
                case 3 -> entry.workload().blockSize();
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
