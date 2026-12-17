package cybershield;

import java.awt.*;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.List;
import javax.swing.*;

final class ClusterDashboard {
    private static final int MAGIC=0x4353484c;
    private final Map<String,Instant> verified=new HashMap<>();
    private final Map<String,Instant> responded=new java.util.concurrent.ConcurrentHashMap<>();
    private final Map<String,String> ports=new HashMap<>();
    void verified(DistributedConfiguration config){
        for(var endpoint:config.endpoints())verified.put(endpoint.label(),Instant.now());
    }

    static String check(String host,int port,int timeout) throws IOException {
        if(!host.equals("127.0.0.1"))host=DesktopNetwork.ipv4(host);
        if(port<1 || port>65535)throw new IllegalArgumentException("Health ports must be 1 to 65535.");
        try(var socket=new Socket()){
            socket.connect(new InetSocketAddress(host,port),timeout);
            socket.setSoTimeout(timeout);
            var out=new DataOutputStream(socket.getOutputStream());
            var in=new DataInputStream(socket.getInputStream());
            out.writeInt(MAGIC);out.writeInt(1);out.flush();
            if(in.readInt()!=MAGIC || in.readInt()!=1)throw new IOException("Unexpected worker health protocol.");
            return switch(in.readInt()){
                case 1 -> "Ready";
                case 2 -> "Busy";
                default -> throw new IOException("Unknown worker state.");
            };
        }
    }

    void show(Component parent,DistributedConfiguration tcp,int ranks,String machines,DesktopNetwork.Profile profile){
        var page=new JPanel(new BorderLayout(8,12));
        page.setPreferredSize(new Dimension(760,480));
        page.setBorder(BorderFactory.createEmptyBorder(12,12,12,12));
        var details=new ExecutionLog(7,74);
        details.setLineWrap(true);details.setWrapStyleWord(true);
        details.setText("Checking local runtime…");
        page.add(new JScrollPane(details),BorderLayout.NORTH);
        var grid=new JPanel(new GridLayout(0,3,8,4));
        grid.add(new JLabel("Configured task endpoint"));
        grid.add(new JLabel("Dedicated health port"));
        grid.add(new JLabel("Last verified batch (UTC)"));
        var fields=new ArrayList<JTextField>();
        for(var endpoint:tcp.endpoints()){
            var field=new JTextField(ports.getOrDefault(endpoint.label(),""));
            fields.add(field);
            var name=new JLabel(endpoint.label());name.setLabelFor(field);
            grid.add(name);grid.add(field);
            grid.add(new JLabel(verified.containsKey(endpoint.label())?verified.get(endpoint.label()).toString():"No batch this session"));
        }
        var center=new JPanel(new BorderLayout(4,8));
        center.add(grid,BorderLayout.NORTH);
        var output=new ExecutionLog(6,74);
        output.setLineWrap(true);output.setWrapStyleWord(true);
        output.setText("Configured only. Enter the optional health ports from authorized workers. Leave unused ports blank.\n"
                +"Health replies show reachability. Run a distributed comparison to verify computation.");
        center.add(new JScrollPane(output));
        page.add(center);
        var check=new JButton("Check worker health");
        page.add(check,BorderLayout.SOUTH);
        DesktopAppearance.polishTables(page);
        new SwingWorker<String,Void>(){
            protected String doInBackground(){
                var text=new StringBuilder("Adapters   /   ");
                try{text.append(DesktopNetwork.addresses());}catch(SocketException e){text.append(e.getMessage());}
                text.append("\nSelected   /   ").append(profile==null?"No physical profile":profile.local()+" → "+profile.peer());
                text.append("\nTCP   /   ").append(DesktopNetwork.isBackend(tcp.classes())?"Classes found":"Build backend or change class directory");
                text.append("\nMPI   /   ").append(ranks).append(" ranks   /   ");
                try{text.append(MpjEnvironment.preferred().home());}catch(IllegalArgumentException e){text.append(e.getMessage());}
                if(!Files.isRegularFile(tcp.classes().resolve("mpi/cybershieldmpi/BatchSimulation.class")))
                    text.append("   /   Build MPI classes");
                text.append("\nMachines   /   ");
                if(machines.isBlank())text.append("No file selected. Local MPI needs none.");
                else try{
                    var path=Path.of(machines);
                    if(Files.size(path)>65536)throw new IOException("Check file size.");
                    var entries=Files.readAllLines(path).stream().map(String::strip).filter(s->!s.isBlank()&&!s.startsWith("#")).toList();
                    text.append(entries.size()<2?"Physical test needs two hosts.":entries.toString());
                    if(profile!=null && (!entries.contains(profile.local())||!entries.contains(profile.peer())))
                        text.append("   /   File differs from active profile.");
                }catch(Exception e){text.append("Check machines file: "+e.getMessage());}
                return text.toString();
            }
            protected void done(){try{details.setText(get());}catch(Exception e){details.setText(e.getMessage());}}
        }.execute();
        check.addActionListener(event->{
            Map<String,String> targets=new LinkedHashMap<>();
            try{
                for(int i=0;i<fields.size();i++){
                    String port=fields.get(i).getText().strip();
                    var endpoint=tcp.endpoints().get(i);
                    ports.put(endpoint.label(),port);
                    if(port.isEmpty())continue;
                    String host=endpoint.host().equals("127.0.0.1")?endpoint.host():DesktopNetwork.ipv4(endpoint.host());
                    int number=Integer.parseInt(port);
                    if(number<1||number>65535||tcp.endpoints().stream().anyMatch(e->e.port()==number))
                        throw new IllegalArgumentException("Use separate health ports from 1 to 65535, distinct from task ports.");
                    if(targets.put(host+":"+number,endpoint.label())!=null)throw new IllegalArgumentException("Duplicate health endpoint.");
                }
                if(targets.isEmpty())throw new IllegalArgumentException("Specify at least one authorized health port.");
            }catch(IllegalArgumentException ex){output.setText(ex.getMessage());return;}
            check.setEnabled(false);output.setText("Checking…");
            new SwingWorker<String,Void>(){
                protected String doInBackground(){
                    var text=new StringBuilder();
                    for(String target:targets.keySet()){
                        String[] pair=target.split(":");
                        text.append(target+"   /   ");
                        long start=System.nanoTime();
                        try{
                            String state=check(pair[0],Integer.parseInt(pair[1]),Math.min(2000,tcp.connectMillis()));
                            text.append(String.format(Locale.ROOT,"%s   %.2f ms",state,(System.nanoTime()-start)/1e6));
                            responded.put(target,Instant.now());
                        }catch(IOException ex){text.append("No valid reply. Check health listener and address. "+ex);}
                        text.append("   /   Last reply: "+responded.getOrDefault(target,null)+"\n");
                    }
                    return text.toString().replace("Last reply: null","No reply this session");
                }
                protected void done(){check.setEnabled(true);try{output.setText(get());}catch(Exception ex){output.setText(ex.getMessage());}}
            }.execute();
        });
        JOptionPane.showMessageDialog(parent,page,"Cluster diagnostics",JOptionPane.PLAIN_MESSAGE);
    }
}
