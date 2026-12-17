package cybershield;

// Project members: Muhammad Hamza Naseer - 247121; Sultan Majeed - 247187.
// Desktop visualization.

import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.KeyEvent;
import java.awt.event.ActionEvent;
import java.awt.geom.AffineTransform;
import java.awt.geom.Point2D;
import javax.swing.*;

/** Renders a copied simulation snapshot; animation never mutates the network. */
public class NetworkDiagramPanel extends JPanel implements Scrollable {
    static final int MAX_VISIBLE_COMPUTERS = 40;
    private final Color healthy = DesktopAppearance.SUCCESS;
    private final Color compromisedColor = DesktopAppearance.ERROR;
    private final Color blockedColor = DesktopAppearance.WARNING;
    private final Color protectedColor = DesktopAppearance.INK;
    private final Color connection = DesktopAppearance.isDark() ? new Color(0x66666D) : new Color(0xAAA9A5);
    private static final Stroke LINK = new BasicStroke(1.2f);
    private static final Stroke BLOCKED = new BasicStroke(1.4f, BasicStroke.CAP_BUTT,
            BasicStroke.JOIN_ROUND, 10f, new float[]{5f, 5f}, 0f);
    private static final long PULSE_NANOS = 560_000_000L;
    private boolean[] compromised = new boolean[0], isolated = new boolean[0], protectedNodes = new boolean[0];
    private boolean[][] connections = new boolean[0][0];
    private long[] pulses = new long[0];
    private String topology = "";
    private int computerCount;
    private final Timer animation;
    private final JLabel inspection = new JLabel("Select a computer to inspect");
    private double zoom = 1;
    private double offsetX;
    private double offsetY;
    private int selected = -1;
    private Point dragOrigin;
    private boolean dragged;

    public NetworkDiagramPanel() {
        setBackground(DesktopAppearance.SURFACE);
        setPreferredSize(new Dimension(760, 560));
        setToolTipText("");
        getAccessibleContext().setAccessibleName("Network diagram");
        animation = new Timer(16, e -> {
            if (!isShowing() || !DesktopAppearance.motionEnabled() || !hasPulse(System.nanoTime())) animationStop();
            repaint();
        });
        animation.setCoalesce(true);
        setFocusable(true);
        getAccessibleContext().setAccessibleDescription("No network initialized.");
        MouseAdapter pointer = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent event) {
                if (SwingUtilities.isLeftMouseButton(event) && hasGraph() && event.getY() >= graphTop()) {
                    requestFocusInWindow();
                    dragOrigin = event.getPoint();
                    dragged = false;
                }
            }

            @Override public void mouseDragged(MouseEvent event) {
                if (dragOrigin == null || zoom <= 1) return;
                if (!dragged && dragOrigin.distance(event.getPoint()) < 4) return;
                dragged = true;
                offsetX += event.getX() - dragOrigin.x;
                offsetY += event.getY() - dragOrigin.y;
                dragOrigin = event.getPoint();
                clampPan();
                repaint();
            }

            @Override public void mouseReleased(MouseEvent event) {
                if (dragOrigin != null && !dragged) inspect(nodeAt(event.getPoint()));
                dragOrigin = null;
            }
        };
        addMouseListener(pointer);
        addMouseMotionListener(pointer);
        bind(KeyEvent.VK_RIGHT, "nextNode", () -> {
            if (hasGraph()) inspect((selected + 1) % computerCount);
        });
        bind(KeyEvent.VK_LEFT, "previousNode", () -> {
            if (hasGraph()) inspect(selected <= 0 ? computerCount - 1 : selected - 1);
        });
        bind(KeyEvent.VK_ESCAPE, "clearNode", () -> inspect(-1));
    }

    JPanel createControls() {
        JPanel tools = new JPanel(new BorderLayout(8, 4));
        JPanel zoomControls = new JPanel(new FlowLayout(FlowLayout.LEADING, 3, 0));
        addControl(zoomControls, "−", "Zoom out", () -> changeZoom(zoom / 1.25));
        addControl(zoomControls, "+", "Zoom in", () -> changeZoom(zoom * 1.25));
        addControl(zoomControls, "Fit", "Fit topology in view", () -> changeZoom(1));
        tools.add(zoomControls, BorderLayout.NORTH);
        inspection.setBorder(BorderFactory.createEmptyBorder(0, 4, 0, 4));
        inspection.setMinimumSize(new Dimension(0, inspection.getPreferredSize().height));
        tools.add(inspection, BorderLayout.CENTER);
        return tools;
    }

    private static void addControl(JPanel tools, String text, String description, Runnable action) {
        JButton button = new JButton(text);
        button.setToolTipText(description);
        button.getAccessibleContext().setAccessibleName(description);
        button.addActionListener(event -> action.run());
        tools.add(button);
    }

    private void bind(int key, String name, Runnable action) {
        getInputMap(WHEN_FOCUSED).put(KeyStroke.getKeyStroke(key, 0), name);
        getActionMap().put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) { action.run(); }
        });
    }

    private void changeZoom(double value) {
        if (!hasGraph()) return;
        zoom = Math.max(1, Math.min(3, value));
        clampPan();
        repaint();
    }

    private void clampPan() {
        double limitX = (zoom - 1) * getWidth() / 2.0;
        double limitY = (zoom - 1) * Math.max(0, getHeight() - graphTop()) / 2.0;
        offsetX = Math.clamp(offsetX, -limitX, limitX);
        offsetY = Math.clamp(offsetY, -limitY, limitY);
    }

    private AffineTransform graphTransform() {
        double centerX = getWidth() / 2.0;
        double centerY = (graphTop() + getHeight()) / 2.0;
        AffineTransform transform = AffineTransform.getTranslateInstance(centerX + offsetX, centerY + offsetY);
        transform.scale(zoom, zoom);
        transform.translate(-centerX, -centerY);
        return transform;
    }

    private int graphTop() {
        return getHeight() < 220 ? 56 : 78;
    }

    private boolean hasGraph() {
        return compromised.length > 0 && getWidth() >= 260 && getHeight() >= 125;
    }

    private void inspect(int node) {
        selected = node;
        updateInspection();
        repaint();
    }

    private void updateInspection() {
        String description = selected < 0 ? "Select a computer to inspect" : describe(selected);
        inspection.setText(description);
        inspection.getAccessibleContext().setAccessibleDescription(description);
        inspection.setToolTipText(description);
    }

    private String describe(int node) {
        var neighbors = new java.util.StringJoiner(", ");
        for (int other = 0; other < connections[node].length; other++) {
            if (connections[node][other]) neighbors.add(Integer.toString(other + 1));
        }
        return "Computer " + (node + 1) + " · " + (compromised[node] ? "Compromised" : "Healthy")
                + (isolated[node] ? " · Isolated" : "") + (protectedNodes[node] ? " · Protected" : "")
                + " · Neighbors " + neighbors.setEmptyValue("none");
    }

    public void showNetwork(Network network, String topology) {
        requireEventThread();
        if (network == null) { clearNetwork(); return; }
        int size = network.getSize();
        boolean comparable = size == computerCount && java.util.Objects.equals(this.topology, topology) && compromised.length == size;
        if (!comparable) {
            zoom = 1;
            offsetX = offsetY = 0;
            inspect(-1);
        }
        boolean[] previous = compromised;
        long[] previousPulses = pulses;
        this.topology = topology;
        computerCount = size;
        if (size > MAX_VISIBLE_COMPUTERS) {
            showOversized(size, topology);
            return;
        }
        compromised = new boolean[size]; isolated = new boolean[size]; protectedNodes = new boolean[size];
        connections = new boolean[size][size]; pulses = new long[size];
        long now = System.nanoTime(); int count = 0;
        for (int index = 0; index < size; index++) {
            ComputerNode computer = network.getComputer(index + 1);
            compromised[index] = computer.isCompromised(); isolated[index] = computer.isIsolated(); protectedNodes[index] = computer.isProtected();
            if (compromised[index]) {
                count++;
                if (DesktopAppearance.motionEnabled()) {
                    if (!comparable || !previous[index]) pulses[index] = now;
                    else if (previousPulses[index] != 0 && now - previousPulses[index] < PULSE_NANOS) pulses[index] = previousPulses[index];
                }
            }
            for (int other = index + 1; other < size; other++) {
                boolean connected = network.areConnected(index + 1, other + 1);
                connections[index][other] = connected; connections[other][index] = connected;
            }
        }
        getAccessibleContext().setAccessibleDescription(topology + ": " + size + " computers, " + count + " compromised, " + (size-count) + " healthy.");
        updateInspection();
        revalidate();
        if (isShowing() && hasPulse(now)) animation.start(); else animationStop();
        repaint();
    }
    void showOversized(int count, String name) {
        requireEventThread();
        computerCount = count;
        topology = name;
        clearSnapshot();
        getAccessibleContext().setAccessibleDescription("Diagram limit: " + MAX_VISIBLE_COMPUTERS
                + " computers. Use the table for larger networks.");
        repaint();
    }

    private boolean hasPulse(long now) { for (long pulse : pulses) if (pulse != 0 && now-pulse < PULSE_NANOS) return true; return false; }
    private void animationStop() { animation.stop(); }
    @Override public void removeNotify() { animationStop(); super.removeNotify(); }

    public void clearNetwork() {
        requireEventThread(); computerCount=0; topology=""; clearSnapshot();
        getAccessibleContext().setAccessibleDescription("No network initialized."); repaint();
    }
    private void clearSnapshot() {
        animationStop();
        zoom = 1;
        offsetX = offsetY = 0;
        inspect(-1);
        compromised=new boolean[0]; isolated=new boolean[0]; protectedNodes=new boolean[0];
        connections=new boolean[0][0]; pulses=new long[0];
        revalidate();
    }
    private void requireEventThread() {
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Update the diagram on the Swing event thread.");
    }
    @Override public boolean getScrollableTracksViewportWidth(){return true;}
    private int canvasHeight() {
        if (compromised.length < 8) return 0;
        if ("Chain".equals(topology)) {
            int columns = Math.min(8, Math.max(2, (getWidth() - 40) / 75));
            return 132 + 42 * ((computerCount - 1) / columns);
        }
        return 120 + computerCount * 9;
    }

    @Override public boolean getScrollableTracksViewportHeight() {
        return !(getParent() instanceof JViewport viewport) || viewport.getHeight() >= canvasHeight();
    }

    @Override public Dimension getPreferredSize() {
        Dimension preferred = super.getPreferredSize();
        if (compromised != null && canvasHeight() > 0) preferred.height = canvasHeight();
        return preferred;
    }
    @Override public Dimension getPreferredScrollableViewportSize(){return getPreferredSize();}
    @Override public int getScrollableUnitIncrement(Rectangle r,int o,int d){return 20;}
    @Override public int getScrollableBlockIncrement(Rectangle r,int o,int d){return 100;}

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics); Graphics2D g=(Graphics2D)graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setColor(DesktopAppearance.INK); g.setFont(getFont().deriveFont(Font.BOLD,14f));
            if (computerCount == 0) {
                g.drawString("Network topology",16,28);g.setFont(getFont().deriveFont(Font.PLAIN,13f));
                g.setColor(DesktopAppearance.MUTED);g.drawString("Initialize a network to view connections.",16,53);return;
            }
            g.drawString(topology + "  /  " + computerCount + " computers",16,25);
            g.setFont(getFont().deriveFont(Font.PLAIN,12f));
            if(computerCount>MAX_VISIBLE_COMPUTERS){g.drawString("Diagram limit: "+MAX_VISIBLE_COMPUTERS+" computers.",16,53);g.drawString("Use the table for this larger network.",16,75);return;}
            drawLegend(g);
            if(!hasGraph()){g.setColor(DesktopAppearance.INK);g.drawString("Enlarge the panel to view the diagram.",16,135);return;}
            g.setColor(DesktopAppearance.BORDER);
            for(int x=16;x<getWidth()-8;x+=19)for(int y=graphTop()+5;y<getHeight()-12;y+=19)g.fillOval(x,y,2,2);
            g.clipRect(0, graphTop(), getWidth(), getHeight() - graphTop());
            g.transform(graphTransform());
            Point[] positions=createPositions();int radius=nodeRadius(positions);
            long now=System.nanoTime();
            for(int a=0;a<computerCount;a++)for(int b=a+1;b<computerCount;b++){
                if(!connections[a][b])continue;
                boolean blocked=isolated[a]||isolated[b];g.setColor(blocked?blockedColor:connection);
                g.setStroke(blocked ? BLOCKED : LINK);
                g.drawLine(positions[a].x,positions[a].y,positions[b].x,positions[b].y);
                if (!blocked && compromised[a] && compromised[b] && DesktopAppearance.motionEnabled()) {
                    long newest = Math.max(pulses[a], pulses[b]);
                    double age = (now - newest) / (double) PULSE_NANOS;
                    if (newest != 0 && age >= 0 && age < 1) {
                        g.setColor(pulseColor(1 - age));
                        g.setStroke(new BasicStroke(2.5f));
                        g.drawLine(positions[a].x, positions[a].y, positions[b].x, positions[b].y);
                    }
                }
            }
            for(int index=0;index<computerCount;index++)drawComputer(g,positions[index],index,radius,now);
        }finally{g.dispose();}
    }

    private void drawLegend(Graphics2D g) {
        int count=0; for(boolean c:compromised)if(c)count++;
        int percent = Math.round(100f * count / computerCount);
        g.setColor(DesktopAppearance.MUTED);
        g.drawString((computerCount-count) + " healthy (" + (100-percent) + "%)  /  " + count
                + " compromised (" + percent + "%)",16,47);
        if (getHeight() >= 220) {
            g.drawString("P protected    I isolated    Dashed links blocked", 16, 68);
        }
        if (getWidth() >= 440) {
            int width = 116;
            int x = getWidth() - width - 16;
            g.setColor(healthy);
            g.fillRoundRect(x, 19, width, 6, 6, 6);
            g.setColor(compromisedColor);
            g.fillRoundRect(x, 19, Math.round(width * count / (float) computerCount), 6, 6, 6);
        }
    }

    private Point[] createPositions() {
        Point[] positions=new Point[computerCount];
        double left=35,right=getWidth()-35,top=graphTop()+21,bottom=Math.max(top,getHeight()-25),w=right-left,h=bottom-top;
        if("Chain".equals(topology)){
            int columns=Math.min(computerCount,Math.min(8,Math.max(2,(getWidth()-40)/75)));
            int rows=(computerCount+columns-1)/columns;
            for(int i=0;i<computerCount;i++){
                int row=i/columns,col=i%columns;if(row%2==1)col=columns-1-col;
                double x=columns==1?(left+right)/2:left+col*w/(columns-1);
                double y=rows==1?(top+bottom)/2:top+row*h/(rows-1);
                positions[i]=new Point((int)x,(int)y);
            }
            return positions;
        }
        double cx=(left+right)/2,cy=(top+bottom)/2;boolean star="Star".equals(topology);
        int first=star?1:0,outer=computerCount-first;if(star)positions[0]=new Point((int)cx,(int)cy);
        for(int i=first;i<computerCount;i++){double angle=-Math.PI/2+2*Math.PI*(i-first)/outer;positions[i]=new Point((int)(cx+w/2*Math.cos(angle)),(int)(cy+h/2*Math.sin(angle)));}
        return positions;
    }
    private int nodeRadius(Point[] positions){
        double nearest=Double.POSITIVE_INFINITY;
        for(int a=0;a<positions.length;a++)for(int b=a+1;b<positions.length;b++)nearest=Math.min(nearest,positions[a].distance(positions[b]));
        return Math.max(6,Math.min(computerCount>20?12:18,(int)(nearest*.34)));
    }
    private Color pulseColor(double intensity) {
        return new Color(compromisedColor.getRed(), compromisedColor.getGreen(), compromisedColor.getBlue(),
                (int) (145 * intensity));
    }

    private void drawComputer(Graphics2D g,Point p,int index,int r,long now){
        Color fill=compromised[index]?compromisedColor:healthy;
        if (index == selected) {
            int focus = r + 8;
            g.setColor(DesktopAppearance.PRIMARY);
            g.setStroke(new BasicStroke(2f));
            g.drawOval(p.x - focus, p.y - focus, focus * 2, focus * 2);
        }
        if(DesktopAppearance.motionEnabled()&&pulses[index]!=0){double t=(now-pulses[index])/(double)PULSE_NANOS;if(t>=0&&t<1){int halo=r+4+(int)(10*t);g.setColor(pulseColor(1 - t));g.setStroke(new BasicStroke(2f));g.drawOval(p.x-halo,p.y-halo,halo*2,halo*2);}}
        if(protectedNodes[index]||isolated[index]){int ring=r+4;g.setColor(isolated[index]?blockedColor:protectedColor);g.setStroke(new BasicStroke(2f));g.drawOval(p.x-ring,p.y-ring,ring*2,ring*2);}
        g.setColor(DesktopAppearance.CANVAS);
        g.fillOval(p.x-r,p.y-r,r*2,r*2);
        g.setColor(fill);
        g.setStroke(new BasicStroke(2f));
        g.drawOval(p.x-r,p.y-r,r*2,r*2);
        g.setColor(fill);
        g.setFont(getFont().deriveFont(Font.BOLD,(float)Math.max(8,Math.min(12,r))));drawCentered(g,Integer.toString(index+1),p.x,p.y+g.getFontMetrics().getAscent()/2-1);
        String flags=(isolated[index]?"I":"")+(protectedNodes[index]?(isolated[index]?" P":"P"):"");
        if(!flags.isEmpty()){g.setFont(getFont().deriveFont(Font.BOLD,10f));g.setColor(isolated[index]?blockedColor:protectedColor);drawCentered(g,flags,p.x,p.y+r+14);}
    }
    private void drawCentered(Graphics2D g,String s,int x,int y){g.drawString(s,x-g.getFontMetrics().stringWidth(s)/2,y);}
    private int nodeAt(Point point) {
        if (!hasGraph() || point.y < graphTop()) return -1;
        Point2D graphPoint;
        try {
            graphPoint = graphTransform().inverseTransform(point, null);
        } catch (java.awt.geom.NoninvertibleTransformException impossible) {
            return -1;
        }
        Point[] points = createPositions();
        double closest = nodeRadius(points) + 5;
        int result = -1;
        for (int i = 0; i < points.length; i++) {
            double distance = points[i].distance(graphPoint);
            if (distance <= closest) {
                closest = distance;
                result = i;
            }
        }
        return result;
    }

    @Override public String getToolTipText(MouseEvent event) {
        int node = nodeAt(event.getPoint());
        return node < 0 ? null : describe(node);
    }
}
