package cybershield;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** IDs are one-based positions in the point list. Only the two Java engines accept arbitrary graphs. */
record LabScenario(String name, List<Node> nodes, Set<Edge> links, int source, int isolate,
                   int protect, int steps, Mode mode) {
    static final int LIMIT = 128;
    enum Mode { Sequential, Pooled }
    record Node(int x, int y) {
        Node {
            if (Math.abs((long)x)>10000 || Math.abs((long)y)>10000) throw new IllegalArgumentException("Move closer to the graph.");
        }
    }
    record Edge(int a,int b) implements Comparable<Edge> {
        Edge {
            if (a == b) throw new IllegalArgumentException("Choose two different computers.");
            if (a > b) { int swap=a; a=b; b=swap; }
        }
        public int compareTo(Edge other) { return a == other.a ? Integer.compare(b,other.b) : Integer.compare(a,other.a); }
        public String toString() { return a + "-" + b; }
    }
    LabScenario {
        nodes = List.copyOf(nodes);
        links = Collections.unmodifiableSet(new TreeSet<>(links));
        int n = nodes.size();
        if (n<3 || n>LIMIT) throw new IllegalArgumentException("Use 3 to " + LIMIT + " computers.");
        if (name.isBlank() || name.toLowerCase(Locale.ROOT).startsWith("<html>") || name.length()>80 || name.chars().anyMatch(Character::isISOControl))
            throw new IllegalArgumentException("Enter a scenario name of 1 to 80 characters.");
        if (source<1 || source>n || isolate<0 || isolate>n || protect<0 || protect>n || protect==source
                || (protect>0 && protect==isolate))
            throw new IllegalArgumentException("Check the source and defence IDs. Protection needs a different healthy node.");
        if (steps<1 || steps>LIMIT || mode==null) throw new IllegalArgumentException("Choose 1 to 128 steps and a CPU engine.");
        for (Edge e : links) if (e.a<1 || e.b>n) throw new IllegalArgumentException("Unknown computer in " + e);
    }
    static LabScenario template(String shape,int n) {
        if (n<3 || n>LIMIT) throw new IllegalArgumentException("Use 3 to 128 computers.");
        Network network = switch(shape) {
            case "Chain" -> NetworkFactory.createChainScenario(n,0);
            case "Ring" -> NetworkFactory.createRingScenario(n,0);
            case "Star" -> NetworkFactory.createStarScenario(n,0);
            default -> throw new IllegalArgumentException("Unknown template");
        };
        var points = new ArrayList<Node>();
        var links = new TreeSet<Edge>();
        boolean star = shape.equals("Star");
        for (int i=1;i<=n;i++) {
            double angle = Math.PI*2*(i-1)/(star?n-1:n)-Math.PI/2;
            points.add(shape.equals("Chain") ? new Node(62*i,0) : star && i==1 ? new Node(0,0)
                    : new Node((int)(160*Math.cos(angle)),(int)(160*Math.sin(angle))));
            for (int j=1;j<i;j++) if (network.areConnected(i,j)) links.add(new Edge(j,i));
        }
        return new LabScenario(shape,points,links,1,0,0,n,Mode.Sequential);
    }
    LabScenario graph(List<Node> points, Set<Edge> edges) {
        return new LabScenario(name,points,edges,source,isolate,protect,steps,mode);
    }
    LabScenario remove(int id) {
        var points = new ArrayList<>(nodes);
        points.remove(id-1);
        var edges = new TreeSet<Edge>();
        for (Edge e : links) if (e.a!=id && e.b!=id) edges.add(new Edge(e.a>id?e.a-1:e.a,e.b>id?e.b-1:e.b));
        if (source==id || isolate==id || protect==id) throw new IllegalArgumentException("Reassign the source or defence before removing this node.");
        return new LabScenario(name,points,edges,source>id?source-1:source,isolate>id?isolate-1:isolate,
                protect>id?protect-1:protect,steps,mode);
    }
    LabScenario defence(int i,int p) { return new LabScenario(name,nodes,links,source,i,p,steps,mode); }
    String strategy() { return isolate==0 && protect==0 ? "No defence" :
            ((isolate>0?"Isolate "+isolate:"")+(protect>0?"  Protect "+protect:"")).strip(); }

    void save(Path file) throws IOException {
        var props = new Properties();
        props.setProperty("format","CyberShield-1");
        props.setProperty("name",name);
        props.setProperty("mode",mode.name());
        props.setProperty("config",source+" "+isolate+" "+protect+" "+steps);
        props.setProperty("size",""+nodes.size());
        for (int i=0;i<nodes.size();i++) props.setProperty("node."+(i+1),nodes.get(i).x+" "+nodes.get(i).y);
        props.setProperty("links",String.join(" ",links.stream().map(Edge::toString).toList()));
        try(var out=Files.newOutputStream(file,StandardOpenOption.CREATE_NEW)){props.store(out,"CyberShield laboratory");}
    }
    static LabScenario load(Path file) throws IOException {
        var props=new Properties(){
            @Override public synchronized Object put(Object key,Object value){
                if(containsKey(key))throw new IllegalArgumentException("Duplicate scenario field: "+key);
                return super.put(key,value);
            }
        };
        try(var in=Files.newInputStream(file)) {
            byte[] data=in.readNBytes(131073);
            if(data.length>131072) throw new IOException("Scenario exceeds 128 KiB.");
            props.load(new ByteArrayInputStream(data));
        }
        try {
            if(!"CyberShield-1".equals(props.getProperty("format"))) throw new IOException("Expected CyberShield-1 format.");
            int n=Integer.parseInt(props.getProperty("size"));
            if(n<3 || n>LIMIT || props.size()!=n+6) throw new IOException("Unexpected fields or node count.");
            var points=new ArrayList<Node>();
            var links=new TreeSet<Edge>();
            for(int i=1;i<=n;i++){
                var xy=props.getProperty("node."+i).split(" ");
                if(xy.length!=2) throw new IOException("Invalid coordinates.");
                points.add(new Node(Integer.parseInt(xy[0]),Integer.parseInt(xy[1])));
            }
            String edges=props.getProperty("links");
            if(!edges.isEmpty()) for(String link:edges.split(" ")){
                String[] pair=link.split("-",-1);
                if(pair.length!=2 || !links.add(new Edge(Integer.parseInt(pair[0]),Integer.parseInt(pair[1]))))
                    throw new IOException("Invalid or duplicate edge: "+link);
            }
            var c=Arrays.stream(props.getProperty("config").split(" ")).mapToInt(Integer::parseInt).toArray();
            if(c.length!=4) throw new IOException("Invalid scenario configuration.");
            return new LabScenario(props.getProperty("name"),points,links,c[0],c[1],c[2],c[3],Mode.valueOf(props.getProperty("mode")));
        } catch(RuntimeException ex){throw new IOException("Invalid scenario. Check identifiers, coordinates, mode and defences.",ex);}
    }

    record Result(LabScenario scenario, List<Set<Integer>> frames, long nanos, java.time.Instant completed) {
        int compromised(){return frames.getLast().size();}
        int healthy(){return scenario.nodes.size()-compromised();}
        int cost(){return (scenario.isolate>0?1:0)+(scenario.protect>0?1:0);}
    }
    Result run() throws InterruptedException {
        var network = new Network(nodes.size());
        for(Edge e:links) network.connect(e.a,e.b);
        network.getComputer(source).compromise();
        if(isolate>0) network.getComputer(isolate).isolate();
        if(protect>0) network.getComputer(protect).protect();
        var frames=new ArrayList<Set<Integer>>();
        frames.add(Set.of(source));
        long elapsed=0;
        try(var cpu=mode==Mode.Sequential?CpuStepExecution.sequential(network):CpuStepExecution.pooled(network,Math.min(4,nodes.size()))) {
            for(int step=0;step<steps;step++) {
                if(Thread.interrupted()) throw new InterruptedException();
                long start=System.nanoTime();
                int changes=cpu.runStep();
                elapsed+=System.nanoTime()-start;
                var frame=new HashSet<Integer>();
                for(int i=1;i<=nodes.size();i++) if(network.getComputer(i).isCompromised()) frame.add(i);
                frames.add(Set.copyOf(frame));
                if(changes==0) break;
            }
        }
        return new Result(this,List.copyOf(frames),elapsed,java.time.Instant.now());
    }

    List<Result> advise() throws InterruptedException {
        int middle=nodes.size()/2+1;
        if(middle==source) middle=1;
        var candidates=new LinkedHashSet<>(List.of(defence(0,0),defence(source,0),defence(0,middle),defence(source,middle),this));
        var results=new ArrayList<Result>();
        for(var scenario:candidates) results.add(scenario.run());
        results.sort(Comparator.comparingInt(Result::compromised).thenComparingInt(Result::cost));
        return List.copyOf(results);
    }
}
