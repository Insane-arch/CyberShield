package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.RowFilter;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.TableRowSorter;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

final class CudaTrialPanel extends JPanel {
    private final TrialTableModel model = new TrialTableModel();
    private static final String ALL = "All configurations";
    private final JTable table = new JTable(model);
    private final TableRowSorter<TrialTableModel> sorter = new TableRowSorter<>(model);
    private final JComboBox<Object> configurationFilter = new JComboBox<>(new Object[]{ALL});
    private final JLabel status = new JLabel("Open a trial CSV or run a benchmark.");
    private SwingWorker<List<CudaBenchmarkTrial>, Void> importer;

    CudaTrialPanel() {
        super(new BorderLayout());
        table.setRowSorter(sorter);
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName("Measured CUDA benchmark trials");
        var renderer = new DefaultTableCellRenderer();
        table.setDefaultRenderer(Double.class, (grid, value, selected, focus, row, column) ->
                renderer.getTableCellRendererComponent(grid, String.format(Locale.ROOT,
                        grid.convertColumnIndexToModel(column) == 8 ? "%.4fx" : "%.6f", value),
                        selected, focus, row, column));
        var tools = new JPanel(new FlowLayout(FlowLayout.LEADING));
        var open = new JButton("Open trial CSV");
        open.addActionListener(event -> chooseCsv());
        configurationFilter.getAccessibleContext().setAccessibleName("Filter trials by configuration");
        configurationFilter.addActionListener(event -> applyFilter());
        tools.add(open);
        tools.add(configurationFilter);
        tools.add(status);
        add(tools, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    void showTrials(List<CudaBenchmarkTrial> trials) {
        model.trials = List.copyOf(trials);
        model.fireTableDataChanged();
        configurationFilter.removeAllItems();
        configurationFilter.addItem(ALL);
        model.trials.stream().map(CudaBenchmarkTrial::configurationId).distinct().sorted()
                .forEach(configurationFilter::addItem);
        configurationFilter.setSelectedItem(ALL);
    }

    private void applyFilter() {
        var selected = configurationFilter.getSelectedItem();
        sorter.setRowFilter(selected instanceof Integer configuration
                ? RowFilter.numberFilter(RowFilter.ComparisonType.EQUAL, configuration, 0) : null);
    }

    private void chooseCsv() {
        var chooser = new JFileChooser();
        chooser.setFileFilter(new FileNameExtensionFilter("CyberShield trial CSV", "csv"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            openCsv(chooser.getSelectedFile().toPath());
        }
    }

    void openCsv(Path path) {
        openCsv(path, ignored -> {});
    }

    void openCsv(Path path, java.util.function.Consumer<List<CudaBenchmarkTrial>> imported) {
        if (importer != null) {
            importer.cancel(true);
        }
        status.setText("Reading " + path.getFileName() + "...");
        importer = new SwingWorker<>() {
            @Override protected List<CudaBenchmarkTrial> doInBackground() throws Exception {
                return CudaBenchmarkTrialCsv.read(path);
            }
            @Override protected void done() {
                if (importer != this) {
                    return;
                }
                importer = null;
                try {
                    var trials = get();
                    showTrials(trials);
                    imported.accept(trials);
                    status.setText(trials.size() + " measured trials from " + path.getFileName());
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
