package cybershield;

import java.awt.BorderLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.OptionalDouble;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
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

    private record Bar(String mode, double value) {}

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
            if (!row.verified()) {
                continue;
            }
            var measured = value(run, row);
            measured.ifPresent(value -> bars.add(new Bar(row.mode().toString(), value)));
        }
        if (bars.isEmpty()) {
            refresh(new JLabel("No verified " + metric.title.toLowerCase(Locale.ROOT) + " values for this scope."));
            return;
        }

        JPanel grid = new JPanel(new GridBagLayout());
        double maximum = bars.stream().mapToDouble(Bar::value).max().orElseThrow();
        for (int index = 0; index < bars.size(); index++) {
            Bar item = bars.get(index);
            var label = new JLabel(item.mode());
            var bar = new JProgressBar(0, 1000);
            bar.setValue(maximum == 0 ? 0 : (int) Math.round(item.value() / maximum * 1000));
            bar.setStringPainted(true);
            bar.setString(String.format(Locale.ROOT, metric.format, item.value()));
            bar.getAccessibleContext().setAccessibleName(item.mode() + " " + scope + " " + metric.title + " " + bar.getString());
            addCell(grid, label, index, 0);
            addCell(grid, bar, index, 1);
        }
        JPanel content = new JPanel(new BorderLayout());
        content.add(grid, BorderLayout.NORTH);
        removeAll();
        add(new JScrollPane(content), BorderLayout.CENTER);
        revalidate();
        repaint();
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
