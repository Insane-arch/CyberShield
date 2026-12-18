package cybershield;

import java.awt.*;
import java.io.*;
import java.lang.management.ManagementFactory;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

final class ResourceMonitor {
    private static final String[] TITLES={"UTC","App CPU","Heap MiB","Free RAM MiB","GPU load","VRAM MiB"};
    private static final String MISSING="Unavailable";
    private final DefaultTableModel samples=new DefaultTableModel(TITLES,0){
        public boolean isCellEditable(int row,int column){return false;}
    };
    private final javax.swing.Timer timer=new javax.swing.Timer(3000,e->refresh());
    private SwingWorker<String[],Void> task;
    private JDialog dialog;

    static void install(JFrame frame,JMenu tools){
        var item=new JMenuItem("Resource monitor…");
        item.setAccelerator(KeyStroke.getKeyStroke("ctrl shift M"));
        var monitor=new ResourceMonitor();
        item.addActionListener(e->monitor.show(frame));
        tools.add(item);
    }
    private void show(JFrame owner){
        if(dialog!=null && dialog.isShowing()){dialog.toFront();return;}
        dialog=new JDialog(owner,"Resource monitor",false);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        var panel=new JPanel(new BorderLayout(8,10));
        panel.setBorder(BorderFactory.createEmptyBorder(14,14,14,14));
        var title=new JLabel("Local resources    /    Every 3 seconds · Last 60 readings");
        title.setFont(title.getFont().deriveFont(Font.BOLD,17f));
        panel.add(title,BorderLayout.NORTH);
        var table=new JTable(samples);
        table.getColumnModel().getColumn(0).setPreferredWidth(190);
        panel.add(new JScrollPane(table));
        var export=new JButton("Export diagnostics…");
        export.addActionListener(e->export());
        var bottom=new JPanel(new BorderLayout(10,0));
        bottom.add(new JLabel("App CPU and heap exclude child processes. GPU values cover device 0."));
        bottom.add(export,BorderLayout.EAST);
        panel.add(bottom,BorderLayout.SOUTH);
        DesktopAppearance.polishTables(panel);
        dialog.setContentPane(panel);
        dialog.setSize(855,406);
        dialog.setLocationRelativeTo(owner);
        dialog.addWindowListener(new java.awt.event.WindowAdapter(){
            public void windowClosed(java.awt.event.WindowEvent e){
                if(e.getWindow()!=dialog)return;
                timer.stop();
                if(task!=null)task.cancel(true);
            }
        });
        dialog.setVisible(true);
        refresh();timer.start();
    }

    static String[] sample() throws InterruptedException{
        var runtime=Runtime.getRuntime();
        String cpu=MISSING,ram=MISSING,load=MISSING,memory=MISSING;
        if(ManagementFactory.getOperatingSystemMXBean() instanceof com.sun.management.OperatingSystemMXBean os){
            double value=os.getProcessCpuLoad();
            if(value>=0)cpu=String.format(Locale.ROOT,"%.1f%%",value*100);
            if(os.getFreeMemorySize()>=0)ram=""+os.getFreeMemorySize()/1048576;
        }
        var system=System.getenv("SystemRoot");
        if(system!=null){
            Path smi=Path.of(system,"System32","nvidia-smi.exe");
            if(Files.isRegularFile(smi))try{
                var result=new NativeProcessExecutor().executeChecked(java.util.List.of(smi.toString(),"-i","0",
                        "--query-gpu=utilization.gpu,memory.used,memory.total","--format=csv,noheader,nounits"),
                        smi.getParent(),Duration.ofSeconds(2));
                String[] values=result.getStandardOutput().strip().split(",\\s*");
                if(values.length==3){
                    if(values[0].matches("[0-9]+"))load=values[0]+"%";
                    if(values[1].matches("[0-9]+") && values[2].matches("[0-9]+"))memory=values[1]+" / "+values[2];
                }
            }catch(IOException unavailable){ /* Keep unavailable readings explicit. */ }
        }
        return new String[]{Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString(),
                cpu,""+(runtime.totalMemory()-runtime.freeMemory())/1048576,ram,load,memory};
    }
    private void refresh(){
        if(!dialog.isShowing() || task!=null)return;
        task=new SwingWorker<>(){
            protected String[] doInBackground()throws Exception{return sample();}
            protected void done(){
                try{
                    if(!isCancelled() && dialog.isShowing()){
                        if(samples.getRowCount()==60)samples.removeRow(59);
                        samples.insertRow(0,get());
                    }
                }catch(Exception ex){if(dialog.isShowing())dialog.setTitle("Resource monitor · sample unavailable");}
                finally{task=null;}
            }
        };
        task.execute();
    }
    private void export(){
        var fc=new JFileChooser();
        fc.setSelectedFile(new File("cybershield-resources.csv"));
        if(fc.showSaveDialog(dialog)!=JFileChooser.APPROVE_OPTION)return;
        try{
            HistoryExportFile.write(fc.getSelectedFile().toPath(),HistoryExportFile.Format.CSV,false,out->{
                out.write(String.join(",",TITLES)+"\n");
                for(int i=0;i<samples.getRowCount();i++){
                    var fields=new String[TITLES.length];
                    for(int j=0;j<fields.length;j++)fields[j]=samples.getValueAt(i,j).toString();
                    out.write(String.join(",",fields)+"\n");
                }
            });
            dialog.setTitle("Resource monitor · CSV saved");
        }catch(Exception ex){JOptionPane.showMessageDialog(dialog,"Choose a new .csv file. "+ex.getMessage());}
    }
}
