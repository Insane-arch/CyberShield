package cybershield;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187
//
// Implementation: Muhammad Hamza Naseer

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Point;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import javax.swing.JPanel;
import javax.swing.Scrollable;
import javax.swing.SwingUtilities;

public class NetworkDiagramPanel extends JPanel implements Scrollable {
    private static final int MAX_VISIBLE_COMPUTERS = 40;

    private static final Color HEALTHY = new Color(27, 115, 75);
    private static final Color COMPROMISED = new Color(185, 44, 51);
    private static final Color CONNECTION = new Color(155, 165, 178);
    private static final Color TEXT = new Color(35, 45, 60);

    private boolean[] compromised = new boolean[0];
    private boolean[] isolated = new boolean[0];
    private boolean[] protectedNodes = new boolean[0];
    private boolean[][] connections = new boolean[0][0];

    private String topology = "";
    private int computerCount;

    public NetworkDiagramPanel() {
        setBackground(Color.WHITE);
        setPreferredSize(new Dimension(760, 560));
    }

    /*
     * Copy a completed simulation state on the Swing event thread.
     * Painting never reads the mutable Network directly.
     */
    public void showNetwork(Network network, String topology) {
        requireEventThread();

        if (network == null) {
            clearNetwork();
            return;
        }

        this.topology = topology;
        computerCount = network.getSize();

        if (computerCount > MAX_VISIBLE_COMPUTERS) {
            clearSnapshot();
            repaint();
            return;
        }

        compromised = new boolean[computerCount];
        isolated = new boolean[computerCount];
        protectedNodes = new boolean[computerCount];
        connections = new boolean[computerCount][computerCount];

        for (int index = 0; index < computerCount; index++) {
            ComputerNode computer = network.getComputer(index + 1);

            compromised[index] = computer.isCompromised();
            isolated[index] = computer.isIsolated();
            protectedNodes[index] = computer.isProtected();

            for (int other = index + 1;
                    other < computerCount; other++) {

                boolean connected =
                        network.areConnected(index + 1, other + 1);

                connections[index][other] = connected;
                connections[other][index] = connected;
            }
        }

        repaint();
    }

    public void clearNetwork() {
        requireEventThread();

        computerCount = 0;
        topology = "";
        clearSnapshot();
        repaint();
    }

    private void clearSnapshot() {
        compromised = new boolean[0];
        isolated = new boolean[0];
        protectedNodes = new boolean[0];
        connections = new boolean[0][0];
    }

    private void requireEventThread() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException(
                    "Update the diagram on the Swing event thread.");
        }
    }

    // Fit the JScrollPane viewport instead of requiring scrolling.
    @Override
    public boolean getScrollableTracksViewportWidth() {
        return true;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return true;
    }

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return getPreferredSize();
    }

    @Override
    public int getScrollableUnitIncrement(
            Rectangle visibleRect, int orientation, int direction) {
        return 20;
    }

    @Override
    public int getScrollableBlockIncrement(
            Rectangle visibleRect, int orientation, int direction) {
        return 100;
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);

        Graphics2D canvas = (Graphics2D) graphics.create();

        try {
            canvas.setRenderingHint(
                    RenderingHints.KEY_ANTIALIASING,
                    RenderingHints.VALUE_ANTIALIAS_ON);

            canvas.setColor(TEXT);

            if (computerCount == 0) {
                canvas.drawString(
                        "Initialize a network to view connections.",
                        16, 30);
                return;
            }

            canvas.drawString(
                    topology + " | Computers: " + computerCount,
                    16, 24);

            if (computerCount > MAX_VISIBLE_COMPUTERS) {
                canvas.drawString(
                        "Diagram limit: "
                        + MAX_VISIBLE_COMPUTERS + " computers.",
                        16, 55);
                canvas.drawString(
                        "Use the table for this larger network.",
                        16, 78);
                return;
            }

            drawLegend(canvas);

            if (getWidth() < 280 || getHeight() < 240) {
                canvas.setColor(TEXT);
                canvas.drawString(
                        "Enlarge the panel to view the diagram.",
                        16, 135);
                return;
            }

            Point[] positions = createPositions();

            // Connections are drawn behind the nodes.
            for (int first = 0; first < computerCount; first++) {
                for (int second = first + 1;
                        second < computerCount; second++) {

                    if (!connections[first][second]) {
                        continue;
                    }

                    canvas.setColor(CONNECTION);

                    if (isolated[first] || isolated[second]) {
                        canvas.setStroke(new BasicStroke(
                                1.5f,
                                BasicStroke.CAP_BUTT,
                                BasicStroke.JOIN_ROUND,
                                10f,
                                new float[]{5f, 5f},
                                0f));
                    } else {
                        canvas.setStroke(new BasicStroke(1.5f));
                    }

                    canvas.drawLine(
                            positions[first].x,
                            positions[first].y,
                            positions[second].x,
                            positions[second].y);
                }
            }

            canvas.setStroke(new BasicStroke(1.5f));

            for (int index = 0; index < computerCount; index++) {
                drawComputer(canvas, positions[index], index);
            }
        } finally {
            canvas.dispose();
        }
    }

    private void drawLegend(Graphics2D canvas) {
        canvas.setColor(HEALTHY);
        canvas.fillOval(16, 39, 12, 12);
        canvas.setColor(TEXT);
        canvas.drawString("Healthy", 36, 50);

        canvas.setColor(COMPROMISED);
        canvas.fillOval(120, 39, 12, 12);
        canvas.setColor(TEXT);
        canvas.drawString("Compromised", 140, 50);

        canvas.drawString(
                "P = protected | I = isolated", 16, 73);
        canvas.drawString(
                "Dashed links: blocked by isolation", 16, 96);
    }

    private Point[] createPositions() {
        Point[] positions = new Point[computerCount];

        // Reserve space above for the legend and below for node labels.
        double left = 35;
        double right = getWidth() - 35;
        double top = 140;
        double bottom = getHeight() - 50;

        double availableWidth = right - left;
        double availableHeight = bottom - top;

        if ("Chain".equals(topology)) {
            int columns = Math.min(
                    computerCount,
                    Math.min(8, Math.max(2, (getWidth() - 40) / 75)));

            int rows = (computerCount + columns - 1) / columns;

            for (int index = 0; index < computerCount; index++) {
                int row = index / columns;
                int column = index % columns;

                if (row % 2 == 1) {
                    column = columns - 1 - column;
                }

                double x = left
                        + column * availableWidth / (columns - 1);

                double y = rows == 1
                        ? (top + bottom) / 2
                        : top + row * availableHeight / (rows - 1);

                positions[index] =
                        new Point((int) x, (int) y);
            }

            return positions;
        }

        double centerX = (left + right) / 2;
        double centerY = (top + bottom) / 2;
        double radiusX = availableWidth / 2;
        double radiusY = availableHeight / 2;

        boolean star = "Star".equals(topology);
        int firstOuter = star ? 1 : 0;
        int outerCount = computerCount - firstOuter;

        if (star) {
            positions[0] =
                    new Point((int) centerX, (int) centerY);
        }

        for (int index = firstOuter;
                index < computerCount; index++) {

            double angle = -Math.PI / 2
                    + 2 * Math.PI
                    * (index - firstOuter) / outerCount;

            positions[index] = new Point(
                    (int) (centerX + radiusX * Math.cos(angle)),
                    (int) (centerY + radiusY * Math.sin(angle)));
        }

        return positions;
    }

    private void drawComputer(
            Graphics2D canvas, Point position, int index) {

        int radius = computerCount > 20 ? 12 : 18;

        canvas.setColor(
                compromised[index] ? COMPROMISED : HEALTHY);

        canvas.fillOval(
                position.x - radius,
                position.y - radius,
                radius * 2,
                radius * 2);

        canvas.setColor(TEXT);
        canvas.drawOval(
                position.x - radius,
                position.y - radius,
                radius * 2,
                radius * 2);

        canvas.setColor(Color.WHITE);
        drawCentered(
                canvas,
                String.valueOf(index + 1),
                position.x,
                position.y + 4);

        String flags = "";

        if (isolated[index]) {
            flags = "I";
        }

        if (protectedNodes[index]) {
            flags += flags.isEmpty() ? "P" : " P";
        }

        if (!flags.isEmpty()) {
            canvas.setColor(TEXT);
            drawCentered(
                    canvas,
                    flags,
                    position.x,
                    position.y + radius + 15);
        }
    }

    private void drawCentered(
            Graphics2D canvas, String text, int centerX, int baseline) {

        FontMetrics metrics = canvas.getFontMetrics();

        canvas.drawString(
                text,
                centerX - metrics.stringWidth(text) / 2,
                baseline);
    }
}