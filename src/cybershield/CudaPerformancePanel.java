package cybershield;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;
import java.util.Locale;
import java.util.OptionalDouble;
import java.util.function.Function;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;

final class CudaPerformancePanel extends JPanel {
    private static final Color CPU = new Color(47, 91, 159);
    private static final Color GPU = new Color(12, 125, 115);
    private static final int BAR_SCALE = 1000;

    private final JTabbedPane charts = new JTabbedPane();

    CudaPerformancePanel() {
        super(new BorderLayout());
        add(charts, BorderLayout.CENTER);
        clearData();
    }

    void clearData() {
        charts.removeAll();
        charts.addTab("CPU and GPU time", new JLabel("Run CUDA to measure execution time."));
        charts.addTab("GPU propagation", new JLabel("Run CUDA to measure propagation time."));
        charts.addTab("Speedup", new JLabel("Run CUDA to compare CPU and GPU execution times."));
    }

    void showData(CudaPerformanceData data) {
        charts.setComponentAt(0, chart(data, 0, true,
                new Metric("CPU (ms)", CPU, 6, s -> OptionalDouble.of(s.cpuMilliseconds())),
                new Metric("GPU total (ms)", GPU, 6, s -> OptionalDouble.of(s.gpuTotalMilliseconds()))));
        charts.setComponentAt(1, chart(data, 0, false,
                new Metric("CUDA event propagation time (ms)", GPU, 6,
                        s -> OptionalDouble.of(s.gpuSpreadMilliseconds()))));
        charts.setComponentAt(2, chart(data, 1, false,
                new Metric("Speedup (CPU time ÷ GPU total time, 1× means equal)", GPU, 4,
                        CudaPerformanceData.Sample::speedup)));
    }

    private record Metric(String title, Color color, int decimalPlaces,
                          Function<CudaPerformanceData.Sample, OptionalDouble> value) {}

    private static JScrollPane chart(CudaPerformanceData data, double minimumScale,
                                     boolean showFasterDevice, Metric... metrics) {
        JPanel rows = new JPanel(new GridBagLayout());
        rows.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        double maximum = minimumScale;
        for (var sample : data.samples()) {
            for (var metric : metrics) {
                maximum = Math.max(maximum, metric.value().apply(sample).orElse(0));
            }
        }
        addCell(rows, new JLabel("Scenario"), 0, 0);
        for (int column = 0; column < metrics.length; column++) {
            addCell(rows, new JLabel(metrics[column].title()), column + 1, 0);
        }
        if (showFasterDevice) {
            addCell(rows, new JLabel("Faster"), metrics.length + 1, 0);
        }
        List<CudaPerformanceData.Sample> samples = data.samples();
        for (int row = 0; row < samples.size(); row++) {
            var sample = samples.get(row);
            addCell(rows, new JLabel(sample.label()), 0, row + 1);
            for (int column = 0; column < metrics.length; column++) {
                Metric metric = metrics[column];
                var value = metric.value().apply(sample);
                addCell(rows, bar(sample.label(), metric, value, maximum), column + 1, row + 1);
            }
            if (showFasterDevice) {
                addCell(rows, new JLabel(sample.fasterDevice()), metrics.length + 1, row + 1);
            }
        }
        JPanel content = new JPanel(new BorderLayout());
        content.add(rows, BorderLayout.NORTH);
        return new JScrollPane(content);
    }

    private static Component bar(String scenario, Metric metric, OptionalDouble value, double maximum) {
        if (value.isEmpty()) {
            return new JLabel("Unavailable");
        }
        double number = value.getAsDouble();
        var bar = new JProgressBar(0, BAR_SCALE);
        bar.setForeground(metric.color());
        bar.setValue(maximum == 0 ? 0 : (int) Math.round(BAR_SCALE * number / maximum));
        bar.setString(String.format(Locale.ROOT, "%." + metric.decimalPlaces() + "f", number));
        bar.setStringPainted(true);
        bar.getAccessibleContext().setAccessibleName(scenario + " " + metric.title() + ": " + bar.getString());
        return bar;
    }

    private static void addCell(JPanel rows, Component cell, int column, int row) {
        var constraints = new GridBagConstraints();
        constraints.gridx = column;
        constraints.gridy = row;
        constraints.weightx = column == 0 ? 0 : 1;
        constraints.fill = GridBagConstraints.HORIZONTAL;
        constraints.insets = new Insets(5, 5, 5, 5);
        rows.add(cell, constraints);
    }
}
