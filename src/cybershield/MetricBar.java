package cybershield;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;

final class MetricBar extends JPanel {
    private static final int SCALE = 1000;

    MetricBar(String name, String value, double measured, double maximum, Color color) {
        super(new BorderLayout(10, 0));
        setOpaque(false);
        JProgressBar track = new JProgressBar(0, SCALE);
        track.setPreferredSize(new Dimension(96, 12));
        track.setForeground(color);
        track.setBorderPainted(false);
        track.setValue(maximum > 0 ? (int) Math.round(SCALE * measured / maximum) : 0);
        track.getAccessibleContext().setAccessibleName(name + " " + value);
        JLabel reading = new JLabel(value);
        reading.setFont(reading.getFont().deriveFont(java.awt.Font.BOLD));
        add(track, BorderLayout.CENTER);
        add(reading, BorderLayout.LINE_END);
    }
}
