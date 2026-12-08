package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;

final class CudaMemoryDashboard extends JPanel {
    private final JPanel controls = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 6));
    private final JButton baselineButton = new JButton("Select baseline profile");
    private final JButton optimizedButton = new JButton("Select optimized profile");
    private final JButton archive = new JButton("Open RTX 3060 report");
    private final JButton compareButton = new JButton("Compare memory profiles");
    private final CudaMemoryTimingTable chart = new CudaMemoryTimingTable();
    private final JComboBox<CudaMemoryComparison.Metric> metrics = new JComboBox<>();
    private List<CudaMemoryComparison> comparisons = List.of();
    private final JLabel status = new JLabel("Choose two memory profile CSV files.");
    private final ProjectPaths paths;
    private final Consumer<Boolean> busy;
    private Path baseline;
    private Path optimized;
    private SwingWorker<List<CudaMemoryComparison>, Void> worker;

    CudaMemoryDashboard(ProjectPaths paths, Consumer<Boolean> busy) {
        super(new BorderLayout(8, 8));
        this.paths = paths;
        this.busy = busy;
        baselineButton.addActionListener(event -> choose(path -> {
            baseline = path;
            baselineButton.setToolTipText(path.toString());
            selectionChanged();
        }));
        optimizedButton.addActionListener(event -> choose(path -> {
            optimized = path;
            optimizedButton.setToolTipText(path.toString());
            selectionChanged();
        }));
        compareButton.addActionListener(event -> compare(baseline, optimized));
        controls.add(baselineButton);
        controls.add(optimizedButton);
        controls.add(compareButton);
        archive.addActionListener(event -> load(() -> CudaMemoryComparisonCsv.read(paths.getDocumentationDirectory()
                .resolve("benchmarks/cuda-memory-comparison.csv")), "RTX 3060 archive"));
        controls.add(archive);
        metrics.getAccessibleContext().setAccessibleName("CUDA memory interval");
        metrics.addActionListener(event -> showMetric());
        controls.add(metrics);
        add(controls, BorderLayout.NORTH);
        add(new JScrollPane(chart), BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        setAvailable(true);
    }

    private void choose(Consumer<Path> selected) {
        var chooser = new JFileChooser(paths.getProjectRoot().toFile());
        chooser.setFileFilter(new FileNameExtensionFilter("CUDA memory profile CSV", "csv"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            selected.accept(chooser.getSelectedFile().toPath());
        }
    }

    private void selectionChanged() {
        status.setText("Baseline: " + fileName(baseline) + " · Optimized: " + fileName(optimized));
        setAvailable(true);
    }

    private static String fileName(Path path) {
        return path == null ? "choose a file" : path.getFileName().toString();
    }

    void compare(Path baselinePath, Path optimizedPath) {
        load(() -> new CudaMemoryComparisonService(paths).compare(
                CudaMemoryProfilePair.read(baselinePath, optimizedPath)), null);
    }

    private void load(Callable<List<CudaMemoryComparison>> reader, String reportName) {
        if (worker != null) {
            return;
        }
        status.setText("Reading and verifying memory comparisons...");
        worker = new SwingWorker<>() {
            @Override protected List<CudaMemoryComparison> doInBackground() throws Exception {
                return reader.call();
            }

            @Override protected void done() {
                try {
                    showComparisons(get());
                    if (reportName != null) {
                        status.setText(reportName + " · " + status.getText());
                    }
                } catch (ExecutionException failure) {
                    status.setText(CudaFailureFeedback.summary(failure.getCause()));
                    status.setToolTipText(CudaFailureFeedback.detail(failure.getCause()));
                } catch (InterruptedException failure) {
                    Thread.currentThread().interrupt();
                    status.setText("Memory comparison interrupted.");
                } finally {
                    worker = null;
                    setAvailable(true);
                    busy.accept(false);
                }
            }
        };
        setAvailable(false);
        busy.accept(true);
        worker.execute();
    }

    void showComparisons(List<CudaMemoryComparison> comparisons) {
        this.comparisons = List.copyOf(comparisons);
        metrics.removeAllItems();
        for (var metric : CudaMemoryComparison.Metric.values()) {
            if (comparisons.stream().anyMatch(item -> item.metric() == metric)) {
                metrics.addItem(metric);
            }
        }
        if (comparisons.stream().anyMatch(item -> item.metric() == CudaMemoryComparison.Metric.TOTAL)) {
            metrics.setSelectedItem(CudaMemoryComparison.Metric.TOTAL);
        }
        status.setText(comparisons.size() + " verified memory comparisons.");
        status.setToolTipText(null);
    }

    private void showMetric() {
        chart.showMetric(comparisons, (CudaMemoryComparison.Metric) metrics.getSelectedItem());
    }

    void setAvailable(boolean available) {
        boolean idle = available && worker == null;
        baselineButton.setEnabled(idle);
        archive.setEnabled(idle);
        optimizedButton.setEnabled(idle);
        compareButton.setEnabled(idle && baseline != null && optimized != null);
    }
}
