package cybershield;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.Locale;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;

final class DistributedPerformancePanel extends JPanel {
    DistributedPerformancePanel() {
        super(new BorderLayout());
        clear();
    }

    void clear() {
        removeAll();
        add(new JLabel("Run a distributed or MPI comparison to measure timing and task allocation."), BorderLayout.NORTH);
        revalidate();
        repaint();
    }

    void showComparison(String mode, DistributedComparison comparison) {
        double local = comparison.localCompute().toNanos() / 1_000_000.0;
        double process = comparison.result().elapsed().toNanos() / 1_000_000.0;
        double maximum = Math.max(local, process);
        JPanel timing = new JPanel(new GridLayout(0, 2, 8, 4));
        timing.setBorder(BorderFactory.createTitledBorder("Elapsed time (ms)"));
        addBar(timing, "Local computation", local, maximum, String.format(Locale.ROOT, "%.3f ms", local));
        addBar(timing, mode + " process", process, maximum, String.format(Locale.ROOT, "%.3f ms", process));

        var tasks = comparison.tasksByExecutor();
        int maxTasks = tasks.values().stream().mapToInt(Integer::intValue).max().orElse(0);
        JPanel allocation = new JPanel(new GridLayout(0, 2, 8, 4));
        allocation.setBorder(BorderFactory.createTitledBorder("Verified tasks by executor"));
        tasks.forEach((executor, count) -> addBar(allocation, executor, count, maxTasks, count.toString()));

        JPanel sections = new JPanel(new BorderLayout(0, 10));
        sections.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        sections.add(timing, BorderLayout.NORTH);
        sections.add(allocation, BorderLayout.CENTER);
        JPanel aligned = new JPanel(new BorderLayout());
        aligned.add(sections, BorderLayout.NORTH);
        removeAll();
        add(new JScrollPane(aligned), BorderLayout.CENTER);
        revalidate();
        repaint();
    }

    private static void addBar(JPanel panel, String label, double value, double maximum, String text) {
        var bar = new JProgressBar(0, 1000);
        bar.setValue(maximum == 0 ? 0 : (int) Math.round(value / maximum * 1000));
        bar.setStringPainted(true);
        bar.setString(text);
        bar.getAccessibleContext().setAccessibleName(label + " " + text);
        panel.add(new JLabel(label));
        panel.add(bar);
    }
}
