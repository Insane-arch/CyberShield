package cybershield;

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.function.Consumer;
import javax.swing.*;

final class LabCanvas extends JPanel {
    private final Consumer<LabScenario> changed;
    private final Consumer<String> status;
    private LabScenario graph;
    private Set<Integer> compromised;
    private int selected=1, moving, linkFrom;
    private double zoom=1, x, y;
    private Point down, drag;
    LabCanvas(Consumer<LabScenario> changed, Consumer<String> status) {
        this.changed=changed;
        this.status=status;
        setPreferredSize(new Dimension(560,315));
        setMinimumSize(new Dimension(320,150));
        setBackground(DesktopAppearance.SURFACE);
        setToolTipText("Drag nodes to move them. Drag the canvas to pan. Use the wheel to zoom.");
        var mouse=new MouseAdapter(){
            public void mousePressed(MouseEvent e){
                if(!isEnabled())return;
                down=drag=e.getPoint();
                moving=hit(down);
                if(moving>0) selected=moving;
                repaint();
            }
            public void mouseDragged(MouseEvent e){
                if(down==null)return;
                if(moving==0){x+=e.getX()-drag.x;y+=e.getY()-drag.y;}
                drag=e.getPoint();
                repaint();
            }
            public void mouseReleased(MouseEvent e){
                if(down==null)return;
                int id=moving;
                boolean moved=down.distance(e.getPoint())>3;
                moving=0;
                down=null;
                try {
                    if(id!=0 && moved && compromised==null){
                        var nodes=new ArrayList<>(graph.nodes());
                        nodes.set(id-1,position(e.getX(),e.getY()));
                        changed.accept(graph.graph(nodes,graph.links()));
                    } else if(id!=0 && linkFrom!=0 && compromised==null){
                        int start=linkFrom;
                        linkFrom=0;
                        var links=new TreeSet<>(graph.links());
                        var edge=new LabScenario.Edge(start,id);
                        if(!links.remove(edge)) links.add(edge);
                        changed.accept(graph.graph(graph.nodes(),links));
                    } else if(id!=0) inspect();
                }catch(IllegalArgumentException ex){status.accept(ex.getMessage());}
                repaint();
            }
            public void mouseWheelMoved(MouseWheelEvent e){scale(Math.pow(1.15,-e.getWheelRotation()));}
        };
        addMouseListener(mouse);addMouseMotionListener(mouse);addMouseWheelListener(mouse);
    }
    void show(LabScenario value,Set<Integer> frame){
        graph=value;
        compromised=frame;
        selected=Math.min(selected,graph.nodes().size());
        linkFrom=0;
        repaint();
    }
    int count(){return graph.nodes().size();}
    void inspect(){
        var neighbours=new TreeSet<Integer>();
        for(var edge:graph.links()){
            if(edge.a()==selected)neighbours.add(edge.b());
            if(edge.b()==selected)neighbours.add(edge.a());
        }
        status.accept("Node "+selected+(infected(selected)?"  ·  compromised":"  ·  healthy")
                +(selected==graph.isolate()?"  ·  isolated":"")+(selected==graph.protect()?"  ·  protected":"")
                +"  ·  neighbours "+neighbours);
    }
    boolean infected(int id){return compromised==null?graph.source()==id:compromised.contains(id);}
    private LabScenario.Node position(int a,int b){
        return new LabScenario.Node((int)Math.round((a-x)/zoom),(int)Math.round((b-y)/zoom));
    }
    void addNode(){
        var nodes=new ArrayList<>(graph.nodes());
        int offset=0;
        var point=position(getWidth()/2,getHeight()/2);
        while(nodes.contains(point)) point=position(getWidth()/2+42*(++offset%5),getHeight()/2+42*(offset/5));
        nodes.add(point);
        changed.accept(graph.graph(nodes,graph.links()));
        selected=nodes.size();
    }
    void removeNode(){changed.accept(graph.remove(selected));}
    void link(){
        if(compromised!=null)throw new IllegalArgumentException("Choose Edit before changing links.");
        linkFrom=selected;
        status.accept("Select a second computer to add or remove its link with "+selected+".");
    }
    void fit(){
        var xs=graph.nodes().stream().mapToInt(LabScenario.Node::x).summaryStatistics();
        var ys=graph.nodes().stream().mapToInt(LabScenario.Node::y).summaryStatistics();
        zoom=Math.max(.01,Math.min(2,Math.min((getWidth()-64.0)/Math.max(1,xs.getMax()-xs.getMin()),
                (getHeight()-64.0)/Math.max(1,ys.getMax()-ys.getMin()))));
        x=(getWidth()-zoom*(xs.getMax()+xs.getMin()))/2;
        y=(getHeight()-zoom*(ys.getMax()+ys.getMin()))/2;
        repaint();
    }
    void scale(double by){
        double next=Math.clamp(zoom*by,.01,6);
        x=getWidth()/2.0+(x-getWidth()/2.0)*next/zoom;
        y=getHeight()/2.0+(y-getHeight()/2.0)*next/zoom;
        zoom=next;repaint();
    }
    Point point(int id){
        if(id==moving && compromised==null)return drag;
        var p=graph.nodes().get(id-1);
        return new Point((int)(x+zoom*p.x()),(int)(y+zoom*p.y()));
    }
    private int hit(Point p){
        for(int i=graph.nodes().size();i>=1;i--)if(point(i).distance(p)<=18)return i;
        return 0;
    }
    protected void paintComponent(Graphics graphics){
        super.paintComponent(graphics);
        Graphics2D g=(Graphics2D)graphics.create();
        try{
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING,RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(DesktopAppearance.MUTED);
            for(var e:graph.links()){
                var a=point(e.a());var b=point(e.b());
                g.drawLine(a.x,a.y,b.x,b.y);
            }
            for(int i=1;i<=graph.nodes().size();i++){
                Point p=point(i);
                g.setColor(DesktopAppearance.SURFACE);g.fillOval(p.x-16,p.y-16,32,32);
                g.setColor(infected(i)?DesktopAppearance.ERROR:DesktopAppearance.SUCCESS);
                g.setStroke(new BasicStroke(2));
                g.drawOval(p.x-16,p.y-16,32,32);
                g.setColor(DesktopAppearance.INK);
                if(i==selected)g.drawOval(p.x-20,p.y-20,40,40);
                String text=""+i;
                g.drawString(text,p.x-g.getFontMetrics().stringWidth(text)/2,p.y+5);
                if(i==graph.isolate()||i==graph.protect())g.drawString(i==graph.isolate()?"I":"P",p.x+15,p.y-15);
            }
        }finally{g.dispose();}
    }
}
