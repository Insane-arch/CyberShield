package cybershield;

import java.awt.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

final class ScenarioLab extends JPanel {
    private LabScenario graph=LabScenario.template("Ring",8);
    private final Deque<LabScenario> undo=new ArrayDeque<>(), redo=new ArrayDeque<>();
    private final JTextField name=new JTextField(14);
    private final JComboBox<LabScenario.Mode> mode=new JComboBox<>(LabScenario.Mode.values());
    private final JSpinner source=number(1), isolate=number(0), protect=number(0), steps=number(1), size=number(3);
    private final JLabel status=new JLabel("Drag computers to reposition them. Select a node to inspect it.");
    private final LabCanvas canvas=new LabCanvas(this::editNodes,this::message);
    private final DefaultListModel<LabScenario> queue=new DefaultListModel<>();
    private final JList<LabScenario> list=new JList<>(queue);
    private final DefaultTableModel rows=new DefaultTableModel(
            new String[]{"Scenario","Strategy","CPU","Steps","Compromised","Healthy","Cost","Step ms"},0){
        public boolean isCellEditable(int r,int c){return false;}
    };
    private final JTable table=new JTable(rows);
    private final JSlider slider=new JSlider(0,0,0);
    private final JLabel counter=new JLabel("Edit graph");
    private final javax.swing.Timer timer=new javax.swing.Timer(500,e->advance());
    private List<LabScenario.Result> results=List.of();
    private LabScenario.Result replay;
    private SwingWorker<List<LabScenario.Result>,Void> worker;
    private final List<JButton> edits=new ArrayList<>();

    static void install(JFrame frame,JMenu tools){
        var item=new JMenuItem("Scenario laboratory…");
        item.setAccelerator(KeyStroke.getKeyStroke("ctrl L"));
        item.addActionListener(new java.awt.event.ActionListener(){
            private JDialog dialog;
            public void actionPerformed(java.awt.event.ActionEvent event){
                if(dialog==null){
                    var lab=new ScenarioLab();
                    dialog=new JDialog(frame,"CyberShield   /   Scenario laboratory",true);
                    dialog.setContentPane(lab);
                    dialog.setMinimumSize(new Dimension(970,620));
                    dialog.setSize(Math.min(1220,frame.getWidth()),Math.min(800,frame.getHeight()));
                    dialog.setLocationRelativeTo(frame);
                    dialog.addWindowListener(new java.awt.event.WindowAdapter(){
                        public void windowClosing(java.awt.event.WindowEvent e){lab.cancel();}
                    });
                    SwingUtilities.invokeLater(lab.canvas::fit);
                }
                dialog.setVisible(true);
            }
        });
        tools.add(item);
    }

    ScenarioLab(){
        super(new BorderLayout(10,8));
        setBorder(BorderFactory.createEmptyBorder(12,14,12,14));
        status.putClientProperty("html.disable",true);
        var form=new JPanel(new GridLayout(0,2,6,6));
        var template=new JComboBox<>(new String[]{"Ring","Chain","Star"});
        size.setValue(8);
        field(form,"Name",name);field(form,"Engine",mode);
        field(form,"Source",source);field(form,"Steps",steps);
        field(form,"Isolate · 0 off",isolate);field(form,"Protect · 0 off",protect);
        field(form,"Template",template);field(form,"Computers",size);
        edit(form,"Build",()->{IntegerInputs.commit(size,"Computers");change(LabScenario.template((String)template.getSelectedItem(),value(size)));canvas.fit();});
        edit(form,"Duplicate",()->{
            if(queue.size()>=24)throw new IllegalArgumentException("Batch limit is 24 scenarios.");
            queue.addElement(read());message("Copy queued. Change settings and duplicate again to compare.");
        });
        edit(form,"Save…",()->file(true));edit(form,"Load…",()->file(false));
        var left=new JPanel(new BorderLayout(0,8));
        left.setPreferredSize(new Dimension(267,420));
        left.add(form,BorderLayout.NORTH);
        list.setCellRenderer((l,v,i,s,f)->new DefaultListCellRenderer().getListCellRendererComponent(l,
                v.name()+"   /   "+v.strategy(),i,s,f));
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        var scroll=new JScrollPane(list);
        scroll.setBorder(BorderFactory.createTitledBorder("Batch copies"));
        left.add(scroll);
        var batch=new JPanel(new GridLayout(1,3,4,4));
        edit(batch,"Edit",()->{change(copy());canvas.fit();});
        edit(batch,"Drop",()->{copy();queue.remove(list.getSelectedIndex());});
        edit(batch,"Batch",()->run(Collections.list(queue.elements()),false));
        left.add(batch,BorderLayout.SOUTH);
        add(left,BorderLayout.WEST);
        var controls=new JPanel(new FlowLayout(FlowLayout.LEADING,4,0));
        edit(controls,"+ Node",()->{prepareEdit();canvas.addNode();});
        edit(controls,"− Node",()->{prepareEdit();canvas.removeNode();});
        edit(controls,"Toggle link",()->{prepareEdit();canvas.link();});
        edit(controls,"Undo",()->history(undo,redo));
        edit(controls,"Redo",()->history(redo,undo));
        button(controls,"−",()->canvas.scale(.8));button(controls,"+",()->canvas.scale(1.25));button(controls,"Fit",canvas::fit);
        var center=new JPanel(new BorderLayout(0,6));
        center.add(controls,BorderLayout.NORTH);
        center.add(canvas);
        var playback=new JPanel(new BorderLayout(4,0));
        var buttons=new JPanel(new FlowLayout(FlowLayout.LEADING,3,0));
        button(buttons,"Edit graph",this::editGraph);
        button(buttons,"Restart",()->{timer.stop();slider.setValue(0);});
        button(buttons,"‹",()->{timer.stop();slider.setValue(slider.getValue()-1);});
        button(buttons,"Play",()->{if(replay!=null){if(slider.getValue()==slider.getMaximum())slider.setValue(0);timer.start();}});
        button(buttons,"Pause",timer::stop);
        button(buttons,"›",()->{timer.stop();advance();});
        var speed=new JComboBox<>(new String[]{"½×","1×","2×"});
        speed.setSelectedIndex(1);
        speed.addActionListener(e->{int ms=1000>>speed.getSelectedIndex();timer.setDelay(ms);timer.setInitialDelay(ms);});
        buttons.add(speed);
        playback.add(buttons,BorderLayout.WEST);playback.add(slider);playback.add(counter,BorderLayout.EAST);
        slider.getAccessibleContext().setAccessibleName("Recorded simulation step");
        slider.addChangeListener(e->display());
        center.add(playback,BorderLayout.SOUTH);
        var split=new JSplitPane(JSplitPane.VERTICAL_SPLIT,center,new JScrollPane(table));
        split.setResizeWeight(.75);
        split.setDividerLocation(340);
        split.setDividerSize(7);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getColumnModel().getColumn(1).setPreferredWidth(165);
        table.getSelectionModel().addListSelectionListener(e->{
            if(e.getValueIsAdjusting()||table.getSelectedRow()<0)return;
            timer.stop();
            replay=results.get(table.getSelectedRow());
            message("Replay   /   "+replay.scenario().name()+"   /   "+replay.scenario().strategy()+"   /   Source "+replay.scenario().source()+"   /   The form retains your draft.");
            slider.setMaximum(replay.frames().size()-1);
            slider.setValue(slider.getMaximum());display();canvas.fit();
        });
        add(split);
        var top=new JPanel(new BorderLayout());
        var title=new JLabel("Scenario laboratory");
        title.setFont(title.getFont().deriveFont(Font.BOLD,21f));
        top.add(title);
        var actions=new JPanel(new FlowLayout(FlowLayout.TRAILING,5,0));
        edit(actions,"Run scenario",()->run(List.of(read()),false));
        edit(actions,"Advise",()->run(List.of(read()),true));
        edit(actions,"Apply selected",()->{
            if(replay==null)throw new IllegalArgumentException("Select a result first.");
            change(replay.scenario());canvas.fit();
        });
        edit(actions,"Report…",this::report);
        button(actions,"Cancel",this::cancel);
        top.add(actions,BorderLayout.EAST);
        add(top,BorderLayout.NORTH);
        var foot=new JPanel(new GridLayout(2,1));
        foot.add(status);
        var note=new JLabel("Custom graphs use Java CPU only.   /   I isolated · P protected   /   Step time excludes setup and replay.   /   Cost = interventions.");
        note.setForeground(DesktopAppearance.MUTED);
        foot.add(note);add(foot,BorderLayout.SOUTH);
        restore(graph);
        DesktopAppearance.polishTables(this);
    }
    private static void field(JPanel form,String text,JComponent value){
        var label=new JLabel(text);label.setLabelFor(value);form.add(label);form.add(value);
    }
    private static JSpinner number(int min){return new JSpinner(new SpinnerNumberModel(min,min,128,1));}
    private static int value(JSpinner spinner){return (int)spinner.getValue();}
    private void message(String value){status.setText(value);status.setToolTipText(value);}
    private JButton button(JPanel parent,String label,Runnable action){
        var b=new JButton(label);
        b.addActionListener(e->{try{action.run();}catch(IllegalArgumentException ex){message(ex.getMessage());}});
        parent.add(b);return b;
    }
    private void edit(JPanel parent,String label,Runnable action){edits.add(button(parent,label,action));}
    private LabScenario copy(){
        if(list.getSelectedValue()==null)throw new IllegalArgumentException("Select a batch copy first.");
        return list.getSelectedValue();
    }
    private LabScenario read(){
        for(var input:List.of(source,isolate,protect,steps)) IntegerInputs.commit(input,"Scenario value");
        return new LabScenario(name.getText().strip(),graph.nodes(),graph.links(),value(source),value(isolate),
                value(protect),value(steps),(LabScenario.Mode)mode.getSelectedItem());
    }
    private void restore(LabScenario next){
        graph=next;name.setText(next.name());mode.setSelectedItem(next.mode());
        source.setValue(next.source());isolate.setValue(next.isolate());protect.setValue(next.protect());steps.setValue(next.steps());
        size.setValue(next.nodes().size());
        editGraph();
    }
    private void prepareEdit(){
        if(replay!=null)throw new IllegalArgumentException("Choose Edit graph to return to the draft, or Apply selected to edit this result.");
        graph=read();
        canvas.show(graph,null);
    }
    private void editNodes(LabScenario next){
        if(next.nodes().size()==graph.nodes().size()){
            var current=read();
            next=current.graph(next.nodes(),next.links());
            graph=current;
        }
        change(next);
    }
    private void change(LabScenario next){
        if(worker!=null)return;
        if(undo.size()==40)undo.removeLast();
        undo.push(graph);redo.clear();restore(next);
    }
    private void history(Deque<LabScenario> from,Deque<LabScenario> to){
        if(from.isEmpty())return;
        to.push(graph);restore(from.pop());canvas.fit();
    }
    private void editGraph(){
        timer.stop();replay=null;table.clearSelection();slider.setMaximum(0);
        counter.setText("Edit graph");canvas.show(graph,null);canvas.fit();
        message(graph.nodes().size()+" computers   /   "+graph.links().size()+" links   /   Drag nodes or select one and choose Toggle link.");
    }
    private void advance(){
        if(slider.getValue()<slider.getMaximum())slider.setValue(slider.getValue()+1);
        if(slider.getValue()==slider.getMaximum())timer.stop();
    }
    private void display(){
        if(replay==null)return;
        int step=slider.getValue();
        var state=replay.frames().get(step);
        canvas.show(replay.scenario(),state);
        counter.setText(step+" / "+slider.getMaximum()+"  ·  "+state.size()+" affected");
    }
    private void report(){
        if(results.isEmpty())throw new IllegalArgumentException("Run a scenario or choose Advise first.");
        var chooser=new JFileChooser();
        chooser.setSelectedFile(new java.io.File("experiments.pdf"));
        chooser.setDialogTitle("Save to a new .pdf or .html file");
        if(chooser.showSaveDialog(this)!=JFileChooser.APPROVE_OPTION)return;
        var path=chooser.getSelectedFile().toPath();
        var format=path.toString().toLowerCase(Locale.ROOT).endsWith(".html")?HistoryExportFile.Format.HTML:HistoryExportFile.Format.PDF;
        var batch=results;
        message("Preparing report…");
        new SwingWorker<java.nio.file.Path,Void>(){
            protected java.nio.file.Path doInBackground()throws Exception{
                return HistoryExportFile.write(path,format,false,out->PrintReport.laboratory(out,batch));
            }
            protected void done(){
                try{message("Saved "+get());}
                catch(Exception ex){message("Report failed. Choose a new .pdf or .html filename. "+ex.getMessage());}
            }
        }.execute();
    }
    private void file(boolean save){
        var fc=new JFileChooser();
        if((save?fc.showSaveDialog(this):fc.showOpenDialog(this))!=JFileChooser.APPROVE_OPTION)return;
        var path=fc.getSelectedFile().toPath();
        try{
            if(save)read().save(path);else change(LabScenario.load(path));
            message((save?"Saved ":"Loaded ")+path.getFileName());
        }catch(java.io.IOException ex){message("Use a valid scenario or a new filename. "+ex.getMessage());}
    }
    @Override public void removeNotify(){cancel();super.removeNotify();}
    private void cancel(){timer.stop();if(worker!=null)worker.cancel(true);}
    private void run(List<LabScenario> jobs,boolean advisor){
        if(jobs.isEmpty())throw new IllegalArgumentException("Use Duplicate to queue scenarios first.");
        if(worker!=null)return;
        timer.stop();canvas.setEnabled(false);edits.forEach(b->b.setEnabled(false));
        message("Evaluating "+(advisor?"defences…":jobs.size()+" scenarios…"));
        worker=new SwingWorker<>(){
            protected List<LabScenario.Result> doInBackground() throws InterruptedException{
                if(advisor)return jobs.getFirst().advise();
                var data=new ArrayList<LabScenario.Result>();
                for(var job:jobs){if(isCancelled())break;data.add(job.run());}
                return List.copyOf(data);
            }
            protected void done(){
                try{
                    results=get();rows.setRowCount(0);
                    for(var r:results){
                        var s=r.scenario();
                        rows.addRow(new Object[]{s.name(),s.strategy(),s.mode(),r.frames().size()-1,
                                r.compromised(),r.healthy(),r.cost(),String.format(Locale.ROOT,"%.4f",r.nanos()/1e6)});
                    }
                    table.setRowSelectionInterval(0,0);
                    message(advisor?"Recommended: "+results.getFirst().scenario().strategy()+"   /   Fewest compromises, then lowest cost. Fixed candidates only.":
                            "Recorded "+results.size()+" runs. Select a row to replay. Compare different initial conditions descriptively only.");
                }catch(java.util.concurrent.CancellationException ex){message("Cancelled. Prior results retained.");}
                catch(Exception ex){message("Simulation failed: "+ex.getMessage());}
                finally{worker=null;canvas.setEnabled(true);edits.forEach(b->b.setEnabled(true));}
            }
        };
        worker.execute();
    }
}
