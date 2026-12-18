package cybershield;

import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.*;

/** GUI owner of one WorkerServer process. No service installation or firewall changes. */
public final class CyberShieldWorker {
    private final JFrame frame = new JFrame("CyberShield Worker");
    private final JComboBox<DesktopNetwork.Address> adapter = new JComboBox<>();
    private final JSpinner task = port("task", 5000), health = port("health", 5100);
    private final JButton start = new JButton("Start worker"), stop = new JButton("Stop"),
            check = new JButton("Check connection");
    private final JLabel status = new JLabel("Stopped");
    private final JTextArea log = new JTextArea(15, 60);
    private volatile Process process;
    private boolean stopping;

    static Process launch(Path core, String address, int task, int health) throws IOException {
        if (task == health) throw new IllegalArgumentException("Choose different worker and health ports.");
        var command = new ArrayList<>(DistributedPrograms.javaCommand(core, DistributedPrograms.WORKER));
        command.addAll(List.of(address, "" + task, "30000", "10000", "" + health));
        return new ProcessBuilder(command).directory(core.toFile()).redirectErrorStream(true).start();
    }

    private static JSpinner port(String key, int fallback) {
        int value = DesktopPreferences.PREFERENCES.getInt("worker." + key, fallback);
        var input = new JSpinner(new SpinnerNumberModel(value > 0 && value <= 65535 ? value : fallback,1,65535,1));
        input.setEditor(new JSpinner.NumberEditor(input, "0"));
        return input;
    }

    private void append(String line) {
        log.append(line + "\n");
        if (log.getDocument().getLength() > 100000) log.replaceRange("",0,20000);
        log.setCaretPosition(log.getDocument().getLength());
    }

    private void state(String text, boolean idle, boolean ready) {
        status.setText(text);
        start.setEnabled(idle);
        task.setEnabled(idle);
        health.setEnabled(idle);
        adapter.setEnabled(idle);
        stop.setEnabled(!idle && !stopping);
        check.setEnabled(ready);
    }

    private String address() { return ((DesktopNetwork.Address)adapter.getSelectedItem()).ip(); }

    private void start() {
        try {
            task.commitEdit();
            health.commitEdit();
            var core = DesktopNetwork.preferredBackend(ProjectPaths.discover().getProjectRoot());
            if (core == null) throw new IOException("Missing backend. Extract the complete Worker ZIP again.");
            Process owned = launch(core,address(),(int)task.getValue(),(int)health.getValue());
            process = owned;
            stopping = false;
            state("Starting…",false,false);
            var prefs = DesktopPreferences.PREFERENCES;
            prefs.putInt("worker.task",(int)task.getValue());
            prefs.putInt("worker.health",(int)health.getValue());
            prefs.put("worker.ip",address());
            Thread.startVirtualThread(() -> monitor(owned));
        } catch (Exception e) { append("Cannot start worker. " + e.getMessage()); }
    }

    private void monitor(Process owned) {
        try (var in = owned.inputReader(java.nio.charset.StandardCharsets.UTF_8)) {
            for (String line; (line = in.readLine()) != null;) {
                String message = line;
                SwingUtilities.invokeLater(() -> {
                    append(message);
                    if (!stopping && message.contains("Waiting for coordinator")) probe();
                });
            }
            owned.waitFor();
        } catch (Exception e) {
            owned.destroyForcibly();
            SwingUtilities.invokeLater(() -> append(e.getMessage()));
        } finally {
            SwingUtilities.invokeLater(() -> {
                process = null;
                state(stopping || (!owned.isAlive() && owned.exitValue()==0) ? "Stopped" : "Failed • see log",true,false);
            });
        }
    }

    private void probe() {
        Process owned = process;
        String ip = address();
        int port = (int)health.getValue();
        check.setEnabled(false);
        Thread.startVirtualThread(() -> {
            String result;
            try { result = ClusterDashboard.check(ip,port,1800); }
            catch (IOException e) { result = "Unreachable"; }
            String value = result;
            SwingUtilities.invokeLater(() -> {
                if (owned != process || stopping) return;
                state(value,false,true);
                append("Health " + ip + ":" + port + " • " + value);
            });
        });
    }

    private void terminate() {
        Process owned = process;
        if (owned != null) owned.destroyForcibly();
    }

    private void show() {
        frame.setIconImage(DesktopIcon.image(64));
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        Runtime.getRuntime().addShutdownHook(new Thread(this::terminate));
        frame.addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) { terminate(); }
        });
        adapter.addItem(new DesktopNetwork.Address("127.0.0.1","This computer only"));
        try {
            for (var item : DesktopNetwork.addresses()) {
                adapter.addItem(item);
                if (item.ip().equals(DesktopPreferences.PREFERENCES.get("worker.ip",""))) adapter.setSelectedItem(item);
            }
        } catch (IOException e) { append("Adapter lookup failed. " + e.getMessage()); }
        var content = new JPanel(new BorderLayout(12,12));
        content.setBorder(BorderFactory.createEmptyBorder(20,20,20,20));
        var header = new JPanel(new BorderLayout(12,12));
        var theme = new JCheckBox("Porcelain", !DesktopAppearance.isDark());
        theme.addActionListener(e -> {
            DesktopAppearance.applyTheme(frame,null,!theme.isSelected());
            DesktopPreferences.putFlag("dark",!theme.isSelected());
        });
        var title = new JLabel("TCP worker");
        title.setFont(title.getFont().deriveFont(Font.BOLD,20f));
        header.add(title, BorderLayout.WEST);
        header.add(status);
        header.add(theme,BorderLayout.EAST);
        var fields = new JPanel(new GridLayout(2,3,12,4));
        for (String label : List.of("Bind address","Worker port","Health port")) fields.add(new JLabel(label));
        fields.add(adapter); fields.add(task); fields.add(health);
        header.add(fields,BorderLayout.SOUTH);
        content.add(header,BorderLayout.NORTH);
        log.setEditable(false);
        log.setLineWrap(true);
        log.setWrapStyleWord(true);
        append("Use a trusted project network. Share the worker port with the coordinator.");
        content.add(new JScrollPane(log));
        var buttons = new JPanel(new FlowLayout(FlowLayout.TRAILING));
        buttons.add(check); buttons.add(stop); buttons.add(start);
        content.add(buttons, BorderLayout.SOUTH);
        start.addActionListener(e -> start());
        stop.addActionListener(e -> { stopping = true; state("Stopping…",false,false); terminate(); });
        check.addActionListener(e -> probe());
        state("Stopped",true,false);
        frame.setContentPane(content);
        frame.setMinimumSize(new Dimension(660,430));
        frame.setSize(880,520);
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            DesktopAppearance.install(DesktopPreferences.flag("dark"));
            new CyberShieldWorker().show();
        });
    }
}
