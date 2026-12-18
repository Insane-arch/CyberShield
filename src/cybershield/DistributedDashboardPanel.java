package cybershield;

import java.awt.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;

/** Unified TCP and MPI desktop workspace. */
final class DistributedDashboardPanel extends JPanel {
    private final JButton run = new JButton("Run distributed comparison"),
            runMpi = new JButton("Run local MPI batch"), runCluster = new JButton("Run physical MPI batch"),
            cancel = new JButton("Cancel run"), networkSetup = new JButton("Update network…");
    private final JSpinner ranks = new JSpinner(new SpinnerNumberModel(3, MpjConfiguration.MIN_RANKS, MpjConfiguration.MAX_RANKS, 1));
    private final JSpinner connectTimeout = new JSpinner(new SpinnerNumberModel(DesktopPreferences.timeout("connect", 5000), 1, 3_600_000, 500)),
            readTimeout = new JSpinner(new SpinnerNumberModel(DesktopPreferences.timeout("read", 10000), 1, 3_600_000, 500));
    private final JLabel status = new JLabel("Workers have not been contacted."),
            timing = new JLabel("Timing appears after a verified run."), networkStatus = new JLabel("No physical network profile selected.");
    private final JCheckBox configure = new JCheckBox("Show configuration", true);
    private final JLabel executionMode = new JLabel("No execution selected");
    private final DistributedPerformancePanel performance = new DistributedPerformancePanel();
    private final JTabbedPane results = new JTabbedPane();
    private final DefaultTableModel workerRows = resultModel("Worker endpoint"), mpiRows = resultModel("Rank");
    private final JTextArea output = new ExecutionLog(0, 0);
    private final JCheckBox localWorkers = new JCheckBox("Launch three local loopback workers for this run");
    private final JTextField classes = new JTextField(24), machines = new JTextField(12);
    private final List<JTextField> hosts = new ArrayList<>();
    private final List<JSpinner> ports = new ArrayList<>();
    private final Consumer<HistoryRecord> history;
    private Thread active;
    private boolean activeCluster, cancellationRequested;
    private final Path root;
    private DesktopNetwork.Profile profile;
    private final ClusterDashboard clusterDashboard=new ClusterDashboard();

    DistributedDashboardPanel() { this(ignored -> {}); }
    DistributedDashboardPanel(Consumer<HistoryRecord> history) {
        super(new BorderLayout(8,6)); this.history = history;
        Path project = Path.of(".").toAbsolutePath().normalize();
        try { project = ProjectPaths.discover().getProjectRoot(); } catch (RuntimeException ignored) {}
        root = project;
        setBorder(BorderFactory.createEmptyBorder(14,14,14,14));

        JPanel top = new JPanel(new BorderLayout(0,6));
        JPanel heading = new JPanel(new BorderLayout(8,5));
        JLabel title = new JLabel("Distributed computing"); title.setFont(title.getFont().deriveFont(Font.BOLD,25f));
        JLabel description = new JLabel("TCP workers  /  Local MPI  /  Physical MPI"); description.setForeground(DesktopAppearance.MUTED);
        JPanel titles = new JPanel(new BorderLayout(0,2)); titles.add(title, BorderLayout.NORTH); titles.add(description, BorderLayout.SOUTH);
        heading.add(titles,BorderLayout.CENTER); JPanel headActions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,2)); headActions.add(networkSetup); heading.add(headActions,BorderLayout.EAST);
        top.add(heading,BorderLayout.NORTH);

        JPanel config = new JPanel() {
            @Override public Dimension getPreferredSize() {
                // Size the two columns to the viewport, independent of text field contents.
                return new Dimension(0, super.getPreferredSize().height);
            }
        };
        config.setLayout(new BoxLayout(config,BoxLayout.Y_AXIS));
        JPanel backend = section("COMPILED BACKEND"); backend.setLayout(new BorderLayout(8,5));
        JLabel classLabel = new JLabel("Sultan’s compiled classes"); classLabel.setLabelFor(classes);
        classes.getAccessibleContext().setAccessibleName(classLabel.getText());
        backend.add(classLabel, BorderLayout.WEST); backend.add(browser(classes,true),BorderLayout.CENTER);
        Path found = DesktopNetwork.preferredBackend(root); if (found != null) classes.setText(found.toString());
        config.add(backend); config.add(Box.createVerticalStrut(8));

        JPanel tcp = section("TCP WORKERS"); tcp.setLayout(new GridBagLayout());
        for (int i=0;i<DistributedConfiguration.WORKER_COUNT;i++) {
            JTextField host = new JTextField("127.0.0.1",10);
            JSpinner port = new JSpinner(new SpinnerNumberModel(5001+i,1,65535,1));
            port.setEditor(new JSpinner.NumberEditor(port, "0"));
            IntegerInputs.preserveUncommittedText(port); port.setPreferredSize(new Dimension(80,28));
            port.getAccessibleContext().setAccessibleName("Worker "+(i+1)+" port");
            host.getAccessibleContext().setAccessibleName("Worker "+(i+1)+" host");
            hosts.add(host); ports.add(port);
            field(tcp,new JLabel("Worker "+(i+1)),host,i,0,true);
            field(tcp,new JLabel("Port"),port,i,2,false);
        }
        for (var spinner : List.of(connectTimeout,readTimeout,ranks)) {
            IntegerInputs.preserveUncommittedText(spinner); spinner.setPreferredSize(new Dimension(95,28));
        }
        field(tcp,new JLabel("Connect (ms)"),connectTimeout,3,0,false);
        field(tcp,new JLabel("Read (ms)"),readTimeout,3,2,false);
        GridBagConstraints opt = constraints(0,4); opt.gridwidth=4; localWorkers.setOpaque(false); tcp.add(localWorkers,opt);

        JPanel mpi = section("MPI CLUSTER"); mpi.setLayout(new GridBagLayout());
        field(mpi,new JLabel("Ranks"),ranks,0,0,false);
        JLabel machinesLabel = new JLabel("Machines file"); machines.getAccessibleContext().setAccessibleName("MPI machines file");
        field(mpi,machinesLabel,browser(machines,false),1,0,true); machinesLabel.setLabelFor(machines);
        JTextArea hint = new JTextArea("Physical mode requires running daemons, matching paths and current LAN addresses. Local mode needs no machines file.",3,22);
        hint.setEditable(false); hint.setOpaque(false); hint.setLineWrap(true); hint.setWrapStyleWord(true); hint.setForeground(DesktopAppearance.MUTED);
        GridBagConstraints h = constraints(0,2); h.gridwidth=2; h.weightx=1; h.fill=GridBagConstraints.HORIZONTAL; mpi.add(hint,h);
        GridBagConstraints filler = constraints(0,3); filler.weighty=1; mpi.add(Box.createVerticalGlue(),filler);
        JPanel sides = new JPanel(new GridLayout(1,2,9,0)); sides.setAlignmentX(Component.LEFT_ALIGNMENT); sides.add(tcp); sides.add(mpi); config.add(sides);
        networkStatus.setVisible(false);
        networkStatus.setForeground(DesktopAppearance.MUTED); networkStatus.setAlignmentX(Component.LEFT_ALIGNMENT); config.add(Box.createVerticalStrut(5)); config.add(networkStatus);
        JPanel footer = section("EXECUTION STATUS");
        JScrollPane configuration = new JScrollPane(config) {
            @Override public Dimension getPreferredSize() {
                Dimension size = super.getPreferredSize();
                int available = DistributedDashboardPanel.this.getHeight()
                        - heading.getPreferredSize().height - footer.getPreferredSize().height;
                // Reserve space for the workspace insets, gaps, tabs and two lines of output.
                size.height = Math.min(size.height, Math.max(115, available - 148));
                return size;
            }
        };
        configuration.setBorder(BorderFactory.createEmptyBorder());
        configuration.getVerticalScrollBar().setUnitIncrement(24);
        top.add(configuration,BorderLayout.CENTER);
        add(top,BorderLayout.NORTH);

        for (JTextField host : hosts) host.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        output.setText("Choose a TCP or MPI run below. Verified tasks appear in the result tabs.");
        output.getAccessibleContext().setAccessibleName("Coordinator output");
        results.addTab("Run output",new JScrollPane(output));
        results.addTab("Worker results",resultTable(workerRows,"Worker results"));
        results.addTab("MPI results",resultTable(mpiRows,"MPI rank results"));
        results.addTab("Performance",performance);
        configure.addActionListener(event -> {
            configuration.setVisible(configure.isSelected());
            top.revalidate();
        });
        headActions.add(configure, 0);
        var diagnostics=new JButton("Worker diagnostics");
        diagnostics.addActionListener(e -> {
            try {clusterDashboard.show(this,selectedConfiguration(),number(ranks),machines.getText().strip(),profile);}
            catch(IllegalArgumentException invalid){status.setText(invalid.getMessage());}
        });
        headActions.add(diagnostics);

        add(results, BorderLayout.CENTER);

        JPanel actions = new JPanel(new GridLayout(1,4,7,6)); actions.add(run); actions.add(runMpi); actions.add(runCluster); actions.add(cancel);
        actions.addComponentListener(new java.awt.event.ComponentAdapter(){ @Override public void componentResized(java.awt.event.ComponentEvent e){ GridLayout layout=(GridLayout)actions.getLayout(); int rows=actions.getWidth()>=880?1:2; if(layout.getRows()!=rows){layout.setRows(rows);actions.revalidate();} } });
        footer.setLayout(new BorderLayout(0,6));
        footer.add(actions,BorderLayout.NORTH);
        JPanel runStatus = new JPanel(new BorderLayout(0, 4));
        runStatus.setOpaque(false);
        executionMode.setForeground(DesktopAppearance.MUTED);
        executionMode.getAccessibleContext().setAccessibleName("Distributed execution mode");
        executionMode.setVisible(false);
        timing.setVisible(false);
        runStatus.add(executionMode, BorderLayout.NORTH);
        status.setFont(status.getFont().deriveFont(Font.BOLD,13f));
        status.getAccessibleContext().setAccessibleName("Distributed execution status"); runStatus.add(status); footer.add(runStatus, BorderLayout.CENTER);
        timing.setForeground(DesktopAppearance.MUTED); timing.setToolTipText("Process time includes launch, verification and communication; it is not compute-only time.");
        footer.add(timing,BorderLayout.SOUTH); add(footer,BorderLayout.SOUTH);
        run.setToolTipText("Use configured workers, or launch managed loopback workers when selected.");
        runMpi.setToolTipText("Run MPJ Express locally using the multicore device.");
        runCluster.setToolTipText("Launch the configured MPI cluster with niodev.");
        restoreActions();
        cancel.setEnabled(false);
        run.addActionListener(e -> start(false,false)); runMpi.addActionListener(e -> start(true,false));
        runCluster.addActionListener(e -> start(true,true)); cancel.addActionListener(e -> cancelRun());
        networkSetup.addActionListener(e -> openNetworkSetup());
        DesktopAppearance.polishTables(this);
    }

    private static JPanel section(String name) {
        JPanel panel = new JPanel(); panel.setBackground(DesktopAppearance.SURFACE);
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(DesktopAppearance.BORDER),
                BorderFactory.createCompoundBorder(BorderFactory.createTitledBorder(BorderFactory.createEmptyBorder(),name),
                        BorderFactory.createEmptyBorder(3,7,5,7))));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT); return panel;
    }
    private static GridBagConstraints constraints(int col,int row) {
        GridBagConstraints c=new GridBagConstraints(); c.gridx=col;c.gridy=row;c.anchor=GridBagConstraints.LINE_START;c.insets=new Insets(2,4,2,4);return c;
    }
    private static void field(JPanel parent,JLabel label,Component control,int row,int column,boolean stretch) {
        label.setLabelFor(control); GridBagConstraints c=constraints(column,row);parent.add(label,c);
        c.gridx++; if(stretch){c.fill=GridBagConstraints.HORIZONTAL;c.weightx=1;}parent.add(control,c);
    }
    private JPanel browser(JTextField field,boolean directory) {
        JPanel p=new JPanel(new BorderLayout(4,0));p.setOpaque(false); JButton button=new JButton("Browse");
        button.setToolTipText(directory?"Choose backend out directory":"Choose MPI machines file");
        button.addActionListener(e -> {
            JFileChooser chooser=new JFileChooser();chooser.setFileSelectionMode(directory?JFileChooser.DIRECTORIES_ONLY:JFileChooser.FILES_ONLY);
            if(!field.getText().isBlank()) try{chooser.setSelectedFile(Path.of(field.getText().strip()).toFile());}catch(IllegalArgumentException ignored){}
            if(chooser.showOpenDialog(this)==JFileChooser.APPROVE_OPTION)field.setText(chooser.getSelectedFile().getAbsolutePath());
        });p.add(field,BorderLayout.CENTER);p.add(button,BorderLayout.EAST);return p;
    }
    void openNetworkSetup() {
        if(active!=null){JOptionPane.showMessageDialog(this,"Finish or cancel the current execution first.");return;}
        DesktopNetwork.Profile chosen=DesktopNetwork.choose(this,root,hosts.getFirst().getText());
        if(chosen==null)return;
        if (!configure.isSelected()) configure.doClick(0);
        profile=chosen;
        DesktopAppearance.notifyStatus(this, "Network profile updated. Connectivity unverified.", false);
        for(JTextField host:hosts)host.setText(profile.peer());
        localWorkers.setSelected(false);ranks.setValue(2);machines.setText(profile.machines().toString());
        networkStatus.setVisible(true);
        networkStatus.setText("Local: "+profile.local()+"  |  Peer: "+profile.peer()+"  |  Profile applied; verify connectivity.");
        status.setForeground(DesktopAppearance.MUTED);status.setText("Endpoints updated. Restart workers/daemons if required and run a test.");
    }
    private void restoreActions() {
        String tcp = DependencyDiagnostics.unavailable(ComparisonMode.TCP_WORKERS);
        String mpi = DependencyDiagnostics.unavailable(ComparisonMode.MPI_RANKS);
        run.setEnabled(tcp.isEmpty());
        runMpi.setEnabled(mpi.isEmpty());
        runCluster.setEnabled(mpi.isEmpty());
        if (!tcp.isEmpty()) run.setToolTipText(tcp);
        if (!mpi.isEmpty()) {
            runMpi.setToolTipText(mpi);
            runCluster.setToolTipText(mpi);
        }
    }
    private void cancelRun(){if(active!=null){cancellationRequested=true;cancel.setEnabled(false);status.setText("Cancelling distributed run…");active.interrupt();}}
    @Override public void removeNotify(){
        if (!DesktopFullscreen.changing(this)) cancelRun();
        super.removeNotify();
    }

    private void start(boolean mpi,boolean cluster) {
        if(active!=null)return;
        final DistributedConfiguration tcp; final MpjConfiguration mpj;
        try {
            if(profile!=null && (cluster && machines.getText().strip().equals(profile.machines().toString()) || !mpi && !localWorkers.isSelected() && hosts.stream().anyMatch(h->h.getText().strip().equals(profile.peer())))) {
                try { if(DesktopNetwork.addresses().stream().noneMatch(a->a.ip().equals(profile.local()))) throw new IllegalArgumentException("Local IP changed. Use Update network before running."); }
                catch(java.net.SocketException failure){throw new IllegalArgumentException("Cannot verify local network adapters.",failure);}
            }
            tcp=mpi?null:selectedConfiguration(); mpj=mpi?(cluster?selectedClusterConfiguration():selectedMpiConfiguration()):null; }
        catch (IllegalArgumentException e) {
            if (!configure.isSelected()) configure.doClick(0);
            status.setForeground(DesktopAppearance.ERROR);
            status.setText(e.getMessage());
            DesktopAppearance.notifyStatus(this, "Check the distributed configuration.", true);
            return;
        }
        if (configure.isSelected()) configure.doClick(0);
        boolean managed=localWorkers.isSelected();
        String modeLabel = mpi ? mpj.executionLabel() : managed ? "Managed loopback TCP" : "Configured TCP workers";
        executionMode.setVisible(true);
        timing.setVisible(true);
        executionMode.setText(mpi ? modeLabel + " · " + mpj.ranks() + " ranks" : modeLabel);
        executionMode.setToolTipText(mpi
                ? (cluster ? mpj.machinesFile().toString() : "multicore device")
                : tcp.endpoints().stream().map(DistributedConfiguration.Endpoint::label)
                        .collect(java.util.stream.Collectors.joining("  |  ")));
        (mpi?mpiRows:workerRows).setRowCount(0);results.setSelectedIndex(0);performance.clear();output.setText("");
        timing.setText("Measuring…"); status.setForeground(DesktopAppearance.PRIMARY);
        status.setText(cluster?"Launching physical MPI cluster…":mpi?"Launching local MPI ranks…":"Contacting the configured workers…");
        run.setEnabled(false);runMpi.setEnabled(false);runCluster.setEnabled(false);networkSetup.setEnabled(false);cancel.setEnabled(true);
        activeCluster=cluster;cancellationRequested=false;cancel.setToolTipText(cluster?"Cancels local launcher; remote ranks may require cleanup.":"Cancel active execution.");
        String mode=cluster?"MPI cluster":mpi?"MPI":"Coordinator";
        active=Thread.ofPlatform().daemon(false).name("CyberShield-distributed").start(()->{
            String message;String details="";DistributedComparison comparison=null;
            try {
                Consumer<String> stream=chunk->SwingUtilities.invokeLater(()->output.append(chunk));
                if(mpi){var result=new MpjExecutionService().execute(mpj,stream);comparison=DistributedComparison.verify(result);
                    message=result.tasks().size()+" tasks verified across "+mpj.ranks()+(cluster?" cluster ranks.":" local ranks.");}
                else {var service=new DistributedCoordinatorService();var result=managed?service.executeWithLoopbackWorkers(tcp,stream):service.execute(tcp,stream);
                    comparison=DistributedComparison.verify(result);message=result.tasks().size()+" worker results match the local reference.";}
            } catch(InterruptedException|java.util.concurrent.CancellationException e){message=mode+" run cancelled.";if(cluster)details="Remote ranks may require manual cleanup.";Thread.currentThread().interrupt();}
            catch(NativeProcessExecutor.NativeProcessException e){message=mode+" exited with code "+e.getExitCode()+". See the run output.";details=e.getStandardError();}
            catch(java.io.IOException|IllegalArgumentException e){message=mode+" run failed. See the run output.";details=e.getMessage();}
            catch(RuntimeException e){message=mode+" encountered an unexpected error.";details=e.toString();}
            var verified=comparison;String diagnostic=details, completion=message;
            SwingUtilities.invokeLater(()->{
                try {
                    // Cancellation may arrive after computation but before the EDT handles the result.
                    boolean cancelled=cancellationRequested;
                    if(diagnostic!=null&&!diagnostic.isBlank())output.append(System.lineSeparator()+diagnostic);
                    status.setText(cancelled && (cluster || (!mpi && !managed)) ? "Local run stopped. Check remote processes."
                            : cancelled ? mode + " run cancelled." : completion);
                    status.setForeground(cancelled ? DesktopAppearance.MUTED
                            : verified != null ? DesktopAppearance.SUCCESS : DesktopAppearance.ERROR);
                    status.setToolTipText(diagnostic == null || diagnostic.isBlank() ? null : diagnostic);
                    if (!cancelled && verified != null && !mpi) clusterDashboard.verified(tcp);
                    if (!cancelled && verified == null) {
                        DesktopAppearance.notifyStatus(this, "Distributed execution failed. See Run output.", true);
                    }
                    if(!cancelled&&verified!=null){populate(mpi?mpiRows:workerRows,verified.result());history.accept(ExternalHistoryCapture.distributed(verified,tcp,mpj,managed));
                        results.setSelectedIndex(mpi?2:1);performance.showComparison(mode,verified);
                        String speedup=verified.speedup().isPresent()?String.format(Locale.ROOT,"%.3f×",verified.speedup().getAsDouble()):"Unavailable";
                        timing.setText(String.format(Locale.ROOT,"Local computation %.3f ms  |  %s process %.3f ms  |  Speedup incl. launch %s",verified.localCompute().toNanos()/1_000_000.0,mode,verified.result().elapsed().toNanos()/1_000_000.0,speedup));
                    }else{timing.setText("Timing requires a verified run.");if(cancelled && (activeCluster || (!mpi && !managed))) output.append("\nCheck remote processes before retrying.");}
                }finally{active=null;activeCluster=false;cancellationRequested=false;restoreActions();networkSetup.setEnabled(true);cancel.setEnabled(false);}
            });
        });
    }
    private static DefaultTableModel resultModel(String executor){return new DefaultTableModel(new String[]{"Task",executor,"Defence","Local count","Remote count","Match"},0){
        @Override public boolean isCellEditable(int r,int c){return false;}
        @Override public Class<?> getColumnClass(int c){return switch(c){case 0,3,4->Integer.class;case 5->Boolean.class;default->String.class;};}
    };}
    private static JScrollPane resultTable(DefaultTableModel model,String name){JTable table=new JTable(model);table.getAccessibleContext().setAccessibleName(name);table.setAutoCreateRowSorter(true);table.getColumnModel().getColumn(1).setPreferredWidth(160);DesktopAppearance.polishTables(table);return new JScrollPane(table);}
    private static void populate(DefaultTableModel model,DistributedResult result){model.setRowCount(0);for(var row:result.tasks())model.addRow(new Object[]{row.id(),row.executor(),row.defence().toString(),row.local(),row.remote(),row.matches()});}
    boolean managesLocalWorkers(){return localWorkers.isSelected();}
    MpjConfiguration selectedMpiConfiguration(){return new MpjConfiguration(selectedClasses(),number(ranks),MpjConfiguration.DEFAULT_TIMEOUT);}
    MpjConfiguration selectedClusterConfiguration(){if(machines.getText().isBlank())throw new IllegalArgumentException("Select an MPI machines file.");return new MpjConfiguration(selectedClasses(),number(ranks),Duration.ofSeconds(90),Path.of(machines.getText().strip()));}
    private Path selectedClasses(){if(classes.getText().isBlank())throw new IllegalArgumentException("Enter the collaborator class directory.");return Path.of(classes.getText().strip());}
    DistributedConfiguration selectedConfiguration(){List<DistributedConfiguration.Endpoint> endpoints=new ArrayList<>();for(int i=0;i<hosts.size();i++)endpoints.add(new DistributedConfiguration.Endpoint(hosts.get(i).getText(),number(ports.get(i))));
        if(localWorkers.isSelected()&&endpoints.stream().anyMatch(e->!e.host().equals("127.0.0.1")))throw new IllegalArgumentException("Local workers require 127.0.0.1 for all three hosts.");
        return new DistributedConfiguration(selectedClasses(),endpoints,number(connectTimeout),number(readTimeout));}
    private static int number(JSpinner s){try{s.commitEdit();return (Integer)s.getValue();}catch(java.text.ParseException e){throw new IllegalArgumentException("Enter a valid number for each setting.",e);}}
}
