package cybershield;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.OptionalDouble;
import javax.swing.JLabel;
import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;

final class ComparisonChart extends JPanel {
    enum Metric {
        TIME("Timing", "%.3f ms"), SPEEDUP("Speedup", "%.3f×"), EFFICIENCY("Efficiency", "%.1f%%");

        final String title;
        final String format;

        Metric(String title, String format) {
            this.title = title;
            this.format = format;
        }
    }

    private record Bar(String mode, OptionalDouble value) {}

    private final ComparisonTiming scope;
    private final Metric metric;

    ComparisonChart(ComparisonTiming scope, Metric metric) {
        super(new BorderLayout());
        this.scope = scope;
        this.metric = metric;
        clear();
    }

    void clear() {
        refresh(new JLabel("Run a verified comparison to see " + scope.toString().toLowerCase(Locale.ROOT) + " measurements."));
    }

    void update(ComparisonRun run) {
        var bars = new ArrayList<Bar>();
        for (var row : run.rows()) {
            bars.add(new Bar(row.mode().toString(), row.verified() ? value(run, row) : OptionalDouble.empty()));
        }
        if (bars.isEmpty()) {
            clear();
            return;
        }

        JPanel grid = new JPanel(new GridBagLayout());
        double maximum = bars.stream().flatMapToDouble(item -> item.value().stream()).max().orElse(0);
        if (metric == Metric.SPEEDUP) maximum = Math.max(1, maximum);
        if (metric == Metric.EFFICIENCY) maximum = Math.max(100, maximum);
        for (int index = 0; index < bars.size(); index++) {
            Bar item = bars.get(index);
            var label = new JLabel(item.mode());
            javax.swing.JComponent reading;
            if (item.value().isPresent()) {
                double number = item.value().getAsDouble();
                reading = new MetricBar(item.mode() + " " + scope + " " + metric.title,
                        String.format(Locale.ROOT, metric.format, number), number, maximum, DesktopAppearance.PRIMARY);
            } else {
                var unavailable = new JLabel("Unavailable");
                unavailable.setForeground(DesktopAppearance.MUTED);
                reading = unavailable;
            }
            addCell(grid, label, index, 0);
            addCell(grid, reading, index, 1);
        }
        JPanel content = new JPanel(new BorderLayout(0, 8));
        content.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        content.add(new JLabel(scope + " ? " + metricDescription()), BorderLayout.NORTH);
        content.add(grid, BorderLayout.CENTER);
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.add(content, BorderLayout.NORTH);
        removeAll();
        add(new JScrollPane(aligned), BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private String metricDescription() {
        return switch (metric) {
            case TIME -> "Elapsed time in milliseconds";
            case SPEEDUP -> "Sequential time ? mode time (1? is equal)";
            case EFFICIENCY -> "Speedup ? recorded parallelism";
        };
    }

    private OptionalDouble value(ComparisonRun run, ComparisonRun.Row row) {
        if (metric != Metric.TIME) {
            var metrics = ComparisonMetrics.from(run.reference(), row.result(), row.correctness(), scope);
            if (metric == Metric.SPEEDUP) {
                return metrics.speedup();
            }
            var efficiency = metrics.efficiency();
            return efficiency.isPresent() ? OptionalDouble.of(efficiency.getAsDouble() * 100) : efficiency;
        }
        var elapsed = row.result().timings().get(scope);
        return elapsed == null ? OptionalDouble.empty() : OptionalDouble.of(scope.milliseconds(elapsed));
    }

    private void refresh(JLabel message) {
        removeAll();
        message.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        add(message, BorderLayout.NORTH);
        revalidate();
        repaint();
    }

    private static void addCell(JPanel grid, javax.swing.JComponent component, int row, int column) {
        var cell = new GridBagConstraints();
        cell.gridx = column;
        cell.gridy = row;
        cell.insets = new Insets(5, 8, 5, 8);
        cell.anchor = GridBagConstraints.LINE_START;
        cell.weightx = column;
        cell.fill = GridBagConstraints.HORIZONTAL;
        grid.add(component, cell);
    }
}
