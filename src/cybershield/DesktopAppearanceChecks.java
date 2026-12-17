package cybershield;

import java.awt.*;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;

/** Visual-layer regression checks. Run on a desktop with a display. */
public final class DesktopAppearanceChecks {
    private DesktopAppearanceChecks() {}
    private static void require(boolean pass,String description){if(!pass)throw new AssertionError(description);}
    private static double contrast(Color first, Color second) {
        double a = luminance(first);
        double b = luminance(second);
        return (Math.max(a, b) + .05) / (Math.min(a, b) + .05);
    }

    private static double luminance(Color color) {
        return .2126 * linear(color.getRed()) + .7152 * linear(color.getGreen()) + .0722 * linear(color.getBlue());
    }

    private static double linear(int channel) {
        double value = channel / 255.0;
        return value <= .04045 ? value / 12.92 : Math.pow((value + .055) / 1.055, 2.4);
    }

    public static void main(String[] args) throws Exception {
        if(GraphicsEnvironment.isHeadless())throw new IllegalStateException("A desktop display is required.");
        Path root=Files.createTempDirectory("cybershield-integrated-backend-");
        try {
            Path expected=root.resolve("backend/out");
            Path classes=expected.resolve("cybershield");Files.createDirectories(classes);
            // Marker files exercise discovery only, not actual backend execution.
            Files.createFile(classes.resolve("WorkerServer.class"));
            require(!expected.equals(DesktopNetwork.findBackend(root)),"Incomplete backend rejected");
            Files.createFile(classes.resolve("MultiWorkerCoordinator.class"));
            require(expected.equals(DesktopNetwork.findBackend(root)),"Integrated backend discovered");
            Path libraries = Files.createDirectories(root.resolve("mpj/lib"));
            Files.createFile(libraries.resolve("starter.jar"));
            try {
                MpjEnvironment.at(libraries.getParent().toString());
                throw new AssertionError("Incomplete MPJ accepted");
            } catch (IllegalArgumentException invalid) {
                require(invalid.getMessage().contains("mpj.jar"), "Missing MPJ library guidance");
            }
            Files.createFile(libraries.resolve("mpj.jar"));
            require(MpjEnvironment.at(libraries.getParent().toString()).home().equals(libraries.getParent()),
                    "Runtime override resolves the selected installation");
            var preferences = java.util.prefs.Preferences.userRoot().node("CyberShieldChecks/" + java.util.UUID.randomUUID());
            try {
                DesktopPreferences.setBackendDirectory(preferences, expected.toString());
                require(expected.equals(DesktopPreferences.backendDirectory(preferences)), "Backend preference round trip");
                preferences.put("backendDirectory", root.resolve("missing").toString());
                require(DesktopPreferences.backendDirectory(preferences) == null, "Missing saved backend falls back to discovery");
                try {
                    DesktopPreferences.setBackendDirectory(preferences, "relative");
                    throw new AssertionError("Relative backend preference accepted");
                } catch (IllegalArgumentException expectedFailure) {
                    require(DesktopPreferences.backendDirectory(preferences) == null, "Invalid path does not replace preference");
                }
                DesktopPreferences.setBackendDirectory(preferences, "");
                require(preferences.get("backendDirectory", null) == null, "Default backend removes the override");
            } finally {
                preferences.removeNode();
            }
        } finally {try(var paths=Files.walk(root)){for(Path p:paths.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
        SwingUtilities.invokeAndWait(()->{
            DesktopAppearance.install(true);
            var chart = new JProgressBar();
            for (boolean dark : new boolean[] {false, true}) {
                DesktopAppearance.install(dark);
                require(DesktopAppearance.CANVAS.getRGB() == (dark ? 0xFF111113 : 0xFFF5F4F1), "Theme canvas");
                require(contrast(DesktopAppearance.PRIMARY, DesktopAppearance.CANVAS) > 7, "Action contrast");
                require(contrast(new JLabel().getForeground(), new JPanel().getBackground()) >= 4.5,
                        "Panel text readability");
                var chartUI = (DesktopAppearance.ChartUI) chart.getUI();
                require(contrast(chartUI.getSelectionBackground(), DesktopAppearance.SURFACE) >= 4.5,
                        "Detached chart label follows active theme");
                for (Color fill : new Color[]{DesktopAppearance.SERIES_ONE, DesktopAppearance.SERIES_TWO,
                        DesktopAppearance.SERIES_THREE})
                    require(contrast(chartUI.getSelectionForeground(), fill) >= 4.5, "Filled chart text contrast");
                for (String type : new String[]{"ToolTip", "Menu", "CheckBoxMenuItem", "ComboBox", "TextArea"})
                    require(contrast(UIManager.getColor(type + ".foreground"), UIManager.getColor(type + ".background")) >= 4.5,
                            type + " contrast");
                JTextField field = new JTextField("Keyboard input");
                require(contrast(field.getForeground(), field.getBackground()) >= 4.5,
                        "Field text readability");
                JTable sample = new JTable(1, 1);
                require(contrast(sample.getSelectionForeground(), sample.getSelectionBackground()) >= 4.5,
                        "Table selection readability");
                require(contrast(DesktopAppearance.MUTED, DesktopAppearance.SURFACE) >= 4.5,
                        "Secondary text readability");
            }
            DesktopAppearance.install(false);
            var log = new ExecutionLog(0, 0);
            log.append("x".repeat(ExecutionLog.LIMIT));
            log.append("last diagnostic");
            require(log.getText().endsWith("last diagnostic") && log.getDocument().getLength() <= ExecutionLog.LIMIT,
                    "Streaming transcript retains the last diagnostic");
            log.setText("a".repeat(ExecutionLog.LIMIT * 2));
            require(log.getDocument().getLength() == ExecutionLog.LIMIT, "Large transcript is bounded");
            log.setText("");
            require(log.getDocument().getLength() == 0, "New run clears the transcript");
            JTabbedPane tabs=new JTabbedPane();
            String[] names={"Network simulation","CUDA / GPU","CPU parallelism","Distributed","Performance comparison","History and reports"};
            JPanel[] panels=new JPanel[names.length];
            for(int i=0;i<names.length;i++){panels[i]=new JPanel();tabs.addTab(names[i],panels[i]);}
            JButton action=new JButton("Run simulation");AtomicInteger calls=new AtomicInteger();action.addActionListener(e->calls.incrementAndGet());panels[0].add(action);
            JTable table=new JTable(new DefaultTableModel(new Object[][]{{"HEALTHY",true}},new Object[]{"State","Match"}){@Override public Class<?> getColumnClass(int column){return column==1?Boolean.class:String.class;}});
            TableCellRenderer bool=table.getDefaultRenderer(Boolean.class);panels[0].add(new JScrollPane(table));
            JTabbedPane results=new JTabbedPane();results.addTab("Output",new JTextArea());results.addTab("Results",new JPanel());panels[3].add(results);
            DesktopAppearance.configureNavigation(tabs);DesktopAppearance.polishTables(tabs);
            require(tabs.getTabCount()==6,"Original workspace count preserved");
            require(tabs.getTabPlacement()==JTabbedPane.LEFT,"Sidebar installed");
            require(table.getDefaultRenderer(Boolean.class)==bool,"Boolean verification renderer preserved");
            require(table.getRowCount()==1&&Boolean.TRUE.equals(table.getValueAt(0,1)),"Result table model preserved");
            require(table.getRowHeight()>=32,"Improved table spacing");
            action.doClick(0);require(calls.get()==1,"Styled button preserves action");
            action.setEnabled(false);action.doClick(0);require(calls.get()==1,"Disabled button remains disabled");
            for(int i=0;i<names.length;i++){tabs.setSelectedIndex(i);require(tabs.getComponentAt(i)==panels[i]&&tabs.getSelectedComponent()==panels[i],"Workspace identity: "+names[i]);}
            require(results.getTabCount()==2,"Nested results preserved");
            NetworkDiagramPanel diagram=new NetworkDiagramPanel();diagram.setSize(760,560);
            JPanel diagramTools = diagram.createControls();
            JLabel inspection = (JLabel) ((BorderLayout) diagramTools.getLayout()).getLayoutComponent(BorderLayout.CENTER);
            Network network=new Network(7);for(int i=1;i<7;i++)network.connect(i,i+1);
            network.getComputer(1).compromise();diagram.showNetwork(network,"Chain");
            require(diagram.getAccessibleContext().getAccessibleDescription().contains("1 compromised"),"Diagram snapshot reflects initial state");
            var nextNode = diagram.getActionMap().get("nextNode");
            nextNode.actionPerformed(null);
            nextNode.actionPerformed(null);
            require(inspection.getText().contains("Computer 2") && inspection.getText().contains("Healthy"),
                    "Keyboard inspection identifies the copied node state");
            require(inspection.getText().contains("Neighbors 1, 3"), "Neighbors come from the displayed snapshot");
            network.getComputer(2).compromise();
            require(diagram.getAccessibleContext().getAccessibleDescription().contains("1 compromised"),"Snapshot does not read mutable network");
            diagram.showNetwork(network,"Chain");require(diagram.getAccessibleContext().getAccessibleDescription().contains("2 compromised"),"Updated state reflected");
            require(inspection.getText().contains("Compromised"), "Selected node updates with the next snapshot");
            var image=new java.awt.image.BufferedImage(760,560,java.awt.image.BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics=image.createGraphics();try{diagram.paint(graphics);}finally{graphics.dispose();}
            diagram.showNetwork(new Network(41),"Chain");require(diagram.getAccessibleContext().getAccessibleDescription().contains("Diagram limit"),"Large-network diagram limit preserved");
            diagram.clearNetwork();require(diagram.getAccessibleContext().getAccessibleDescription().contains("No network"),"Reset clears snapshot");
            require(inspection.getText().equals("Select a computer to inspect"), "Reset clears node inspection");
            // Reapplying the visual layer must not duplicate button listeners.
            DesktopAppearance.polishTables(tabs);action.setEnabled(true);action.doClick(0);require(calls.get()==2,"Repeated styling preserves action ownership");
        });
        System.out.println("DESKTOP APPEARANCE CHECKS: PASS");
    }
}
