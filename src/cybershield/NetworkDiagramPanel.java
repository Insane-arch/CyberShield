package cybershield;

// Project members: Muhammad Hamza Naseer - 247121; Sultan Majeed - 247187.
// Desktop visualization.

import java.awt.*;
import java.awt.event.MouseEvent;
import javax.swing.*;

/** Renders a copied simulation snapshot; animation never mutates the network. */
public class NetworkDiagramPanel extends JPanel implements Scrollable {
    static final int MAX_VISIBLE_COMPUTERS = 40;
    private static final Color HEALTHY = new Color(4, 120, 87), COMPROMISED = new Color(190, 42, 55),
            CONNECTION = new Color(164, 181, 199),
            PROTECTED = new Color(8, 145, 178), ISOLATED = new Color(180, 115, 16), GRID = new Color(233, 240, 247);
    private static final long PULSE_NANOS = 560_000_000L;
    private boolean[] compromised = new boolean[0], isolated = new boolean[0], protectedNodes = new boolean[0];
    private boolean[][] connections = new boolean[0][0];
    private long[] pulses = new long[0];
    private String topology = "";
    private int computerCount;
    private final Timer animation;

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
    }

    public void showNetwork(Network network, String topology) {
        requireEventThread();
        if (network == null) { clearNetwork(); return; }
        int size = network.getSize();
        boolean comparable = size == computerCount && java.util.Objects.equals(this.topology, topology) && compromised.length == size;
        boolean[] previous = compromised;
        long[] previousPulses = pulses;
        this.topology = topology;
        computerCount = size;
        if (size > MAX_VISIBLE_COMPUTERS) {
            clearSnapshot();
            getAccessibleContext().setAccessibleDescription("Diagram limit: " + MAX_VISIBLE_COMPUTERS + " computers. Use the table for larger networks.");
            repaint(); return;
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
        if (isShowing() && hasPulse(now)) animation.start(); else animationStop();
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
        animationStop(); compromised=new boolean[0]; isolated=new boolean[0]; protectedNodes=new boolean[0];
        connections=new boolean[0][0]; pulses=new long[0];
    }
    private void requireEventThread() {
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Update the diagram on the Swing event thread.");
    }
    @Override public boolean getScrollableTracksViewportWidth(){return true;}
    @Override public boolean getScrollableTracksViewportHeight(){return true;}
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
            if(getWidth()<280||getHeight()<240){g.setColor(DesktopAppearance.INK);g.drawString("Enlarge the panel to view the diagram.",16,135);return;}
            g.setColor(DesktopAppearance.isDark() ? DesktopAppearance.BORDER : GRID);
            for(int x=16;x<getWidth()-8;x+=19)for(int y=125;y<getHeight()-12;y+=19)g.fillOval(x,y,2,2);
            Point[] positions=createPositions();int radius=nodeRadius(positions);
            long now=System.nanoTime();
            for(int a=0;a<computerCount;a++)for(int b=a+1;b<computerCount;b++){
                if(!connections[a][b])continue;
                boolean blocked=isolated[a]||isolated[b];g.setColor(blocked?ISOLATED:CONNECTION);
                g.setStroke(blocked?new BasicStroke(1.5f,BasicStroke.CAP_BUTT,BasicStroke.JOIN_ROUND,10f,new float[]{5f,5f},0f):new BasicStroke(1.7f));
                g.drawLine(positions[a].x,positions[a].y,positions[b].x,positions[b].y);
            }
            for(int index=0;index<computerCount;index++)drawComputer(g,positions[index],index,radius,now);
        }finally{g.dispose();}
    }

    private void drawLegend(Graphics2D g) {
        int count=0; for(boolean c:compromised)if(c)count++;
        g.setColor(DesktopAppearance.MUTED);g.drawString((computerCount-count)+" healthy  /  "+count+" compromised",16,47);
        g.setColor(HEALTHY);g.fillOval(16,62,10,10);g.setColor(DesktopAppearance.INK);g.drawString("Healthy",31,72);
        g.setColor(COMPROMISED);g.fillOval(105,62,10,10);g.setColor(DesktopAppearance.INK);g.drawString("Compromised",120,72);
        g.setColor(DesktopAppearance.MUTED);g.drawString("P = protected  |  I = isolated",16,94);
        g.drawString("Dashed links: blocked by isolation",16,111);
    }

    private Point[] createPositions() {
        Point[] positions=new Point[computerCount];
        double left=35,right=getWidth()-35,top=145,bottom=getHeight()-42,w=right-left,h=bottom-top;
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
    private void drawComputer(Graphics2D g,Point p,int index,int r,long now){
        Color fill=compromised[index]?COMPROMISED:HEALTHY;
        if(DesktopAppearance.motionEnabled()&&pulses[index]!=0){double t=(now-pulses[index])/(double)PULSE_NANOS;if(t>=0&&t<1){int halo=r+4+(int)(10*t);g.setColor(new Color(190,42,55,(int)(130*(1-t))));g.setStroke(new BasicStroke(2f));g.drawOval(p.x-halo,p.y-halo,halo*2,halo*2);}}
        if(protectedNodes[index]||isolated[index]){int ring=r+4;g.setColor(isolated[index]?ISOLATED:PROTECTED);g.setStroke(new BasicStroke(2f));g.drawOval(p.x-ring,p.y-ring,ring*2,ring*2);}
        g.setColor(new Color(20,35,55,25));g.fillOval(p.x-r,p.y-r+2,r*2,r*2);
        g.setPaint(new GradientPaint(p.x,p.y-r,fill.brighter(),p.x,p.y+r,fill));g.fillOval(p.x-r,p.y-r,r*2,r*2);
        g.setColor(fill.darker());g.setStroke(new BasicStroke(1.2f));g.drawOval(p.x-r,p.y-r,r*2,r*2);
        g.setColor(Color.WHITE);g.setFont(getFont().deriveFont(Font.BOLD,(float)Math.max(8,Math.min(12,r))));drawCentered(g,Integer.toString(index+1),p.x,p.y+g.getFontMetrics().getAscent()/2-1);
        String flags=(isolated[index]?"I":"")+(protectedNodes[index]?(isolated[index]?" P":"P"):"");
        if(!flags.isEmpty()){g.setFont(getFont().deriveFont(Font.BOLD,10f));g.setColor(isolated[index]?ISOLATED:PROTECTED);drawCentered(g,flags,p.x,p.y+r+14);}
    }
    private void drawCentered(Graphics2D g,String s,int x,int y){g.drawString(s,x-g.getFontMetrics().stringWidth(s)/2,y);}
    @Override public String getToolTipText(MouseEvent e){
        if(computerCount<=0||computerCount>MAX_VISIBLE_COMPUTERS||getWidth()<280||getHeight()<240)return null;
        Point[] points=createPositions();int radius=nodeRadius(points)+5;
        for(int i=0;i<points.length;i++)if(points[i].distance(e.getPoint())<=radius)return "Computer "+(i+1)+" — "+(compromised[i]?"Compromised":"Healthy")+(isolated[i]?" | Isolated":"")+(protectedNodes[i]?" | Protected":"");
        return null;
    }
}
