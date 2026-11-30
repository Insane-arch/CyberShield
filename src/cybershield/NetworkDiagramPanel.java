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
import java.awt.RenderingHints;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

public class NetworkDiagramPanel extends JPanel {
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
        setPreferredSize(new Dimension(760, 660));
    }

    /*
     * Call on the Swing event thread after simulation work finishes.
     * Copy states instead of retaining the mutable Network object.
     */
    public void showNetwork(Network network, String topology) {
        requireEventThread();

        if (network == null) {
            clearNetwork();
            return;
        }

        this.topology = topology;
        computerCount = network.getSize();

        // Large networks remain available in the full state table.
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
                        "Initialize a network to display its connections.",
                        20, 35);
                return;
            }

            canvas.drawString(
                    topology + " | Computers: " + computerCount,
                    20, 25);

            if (computerCount > MAX_VISIBLE_COMPUTERS) {
                canvas.drawString(
                        "Diagram available for up to "
                        + MAX_VISIBLE_COMPUTERS + " computers.",
                        20, 60);

                canvas.drawString(
                        "Use the computer-state table for this network.",
                        20, 85);
                return;
            }

            drawLegend(canvas);

            Point[] positions = createPositions();

            // Draw actual connections first, behind the computers.
            for (int first = 0; first < computerCount; first++) {
                for (int second = first + 1;
                        second < computerCount; second++) {

                    if (!connections[first][second]) {
                        continue;
                    }

                    boolean blockedByIsolation =
                            isolated[first] || isolated[second];

                    canvas.setColor(CONNECTION);

                    if (blockedByIsolation) {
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
        canvas.fillOval(20, 42, 12, 12);
        canvas.setColor(TEXT);
        canvas.drawString("Healthy", 40, 53);

        canvas.setColor(COMPROMISED);
        canvas.fillOval(130, 42, 12, 12);
        canvas.setColor(TEXT);
        canvas.drawString("Compromised", 150, 53);

        canvas.drawString(
                "P = protected | I = isolated", 20, 78);

        canvas.drawString(
                "Dashed links: blocked by isolation", 20, 100);
    }

    private Point[] createPositions() {
        Point[] positions = new Point[computerCount];

        int width = Math.max(getWidth(), 760);
        int height = Math.max(getHeight(), 660);

        if ("Chain".equals(topology)) {
            int columns = Math.min(8, computerCount);
            int rows = (computerCount + columns - 1) / columns;

            double spacingX = (width - 100.0)
                    / Math.max(1, columns - 1);
            double spacingY = (height - 220.0)
                    / Math.max(1, rows - 1);

            for (int index = 0; index < computerCount; index++) {
                int row = index / columns;
                int column = index % columns;

                // Alternate direction to keep consecutive nodes close.
                if (row % 2 == 1) {
                    column = columns - 1 - column;
                }

                positions[index] = new Point(
                        (int) (50 + column * spacingX),
                        rows == 1
                                ? height / 2
                                : (int) (160 + row * spacingY));
            }

            return positions;
        }

        int centerX = width / 2;
        int centerY = 120 + (height - 120) / 2;
        double radiusX = (width - 100) / 2.0;
        double radiusY = (height - 240) / 2.0;

        boolean star = "Star".equals(topology);
        int firstOuter = star ? 1 : 0;
        int outerCount = computerCount - firstOuter;

        if (star) {
            positions[0] = new Point(centerX, centerY);
        }

        for (int index = firstOuter;
                index < computerCount; index++) {

            double angle = -Math.PI / 2
                    + 2 * Math.PI
                    * (index - firstOuter) / outerCount;

            positions[index] = new Point(
                    centerX + (int) (radiusX * Math.cos(angle)),
                    centerY + (int) (radiusY * Math.sin(angle)));
        }

        return positions;
    }

    private void drawComputer(
            Graphics2D canvas, Point position, int index) {

        int radius = computerCount > 20 ? 13 : 18;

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
                    canvas, flags, position.x,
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