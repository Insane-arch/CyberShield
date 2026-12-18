package cybershield;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Path;
import javax.swing.*;

final class DesktopSettings {
    private DesktopSettings() {}

    static JMenuItem menuItem(JFrame owner, JTabbedPane workspaces) {
        JMenuItem item = new JMenuItem("Settings...");
        item.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_COMMA, InputEvent.CTRL_DOWN_MASK));
        item.addActionListener(event -> show(owner, workspaces));
        return item;
    }

    private static void show(JFrame owner, JTabbedPane workspaces) {
        JComboBox<String> theme = new JComboBox<>(new String[]{"Obsidian", "Porcelain"});
        theme.setSelectedIndex(DesktopPreferences.flag("dark") ? 0 : 1);
        JLabel themeLabel = new JLabel("Appearance");
        themeLabel.setLabelFor(theme);
        JTextField mpj = new JTextField(DesktopPreferences.mpjHome(), 34);
        JButton browseMpj = new JButton("Browse");
        browseMpj.addActionListener(event -> browse(mpj));
        JPanel runtime = new JPanel(new BorderLayout(6, 0));
        runtime.add(mpj, BorderLayout.CENTER);
        runtime.add(browseMpj, BorderLayout.EAST);
        JLabel runtimeLabel = new JLabel("MPJ Express directory (blank uses MPJ_HOME)");
        runtimeLabel.setLabelFor(mpj);
        JSpinner connect = new JSpinner(new SpinnerNumberModel(DesktopPreferences.timeout("connect", 5000), 1, 3600000, 500));
        JSpinner read = new JSpinner(new SpinnerNumberModel(DesktopPreferences.timeout("read", 10000), 1, 3600000, 500));
        JPanel timeouts = new JPanel(new GridLayout(1, 4, 8, 0));
        JLabel connectLabel = new JLabel("Connect (ms)");
        connectLabel.setLabelFor(connect);
        JLabel readLabel = new JLabel("Read (ms)");
        readLabel.setLabelFor(read);
        timeouts.add(connectLabel);
        timeouts.add(connect);
        timeouts.add(readLabel);
        timeouts.add(read);
        JCheckBox motion = new JCheckBox("Reduce motion", !DesktopAppearance.motionEnabled());
        if (Boolean.getBoolean("cybershield.reduceMotion")) {
            motion.setEnabled(false);
            motion.setToolTipText("Reduced motion is required by the launch configuration.");
        }
        JTextField backend = new JTextField(34);
        Path current = DesktopPreferences.backendDirectory();
        if (current != null) backend.setText(current.toString());
        JLabel backendLabel = new JLabel("Default distributed backend directory");
        backendLabel.setLabelFor(backend);
        JButton browse = new JButton("Browse");
        browse.addActionListener(event -> browse(backend));

        JPanel field = new JPanel(new BorderLayout(6, 0));
        field.add(backend, BorderLayout.CENTER);
        field.add(browse, BorderLayout.EAST);
        JLabel guidance = new JLabel("Leave blank for automatic discovery. Changes apply on next launch.");
        guidance.setForeground(DesktopAppearance.MUTED);

        JTextField project = new JTextField(DesktopPreferences.project());
        JButton selectProject = new JButton("Browse");
        selectProject.addActionListener(e -> browse(project));
        JButton defaults = new JButton("Restore defaults");
        defaults.addActionListener(event -> {
            theme.setSelectedIndex(0);
            mpj.setText("");
            project.setText("");
            connect.setValue(5000);
            read.setValue(10000);
            motion.setSelected(Boolean.getBoolean("cybershield.reduceMotion"));
            backend.setText("");
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        actions.add(defaults);
        JLabel validation = new JLabel(" ");
        validation.setForeground(DesktopAppearance.ERROR);
        JPanel page = new JPanel(new GridLayout(0, 1, 0, 4));
        page.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
        page.add(themeLabel);
        page.add(theme);
        page.add(motion);
        if (Distribution.BUNDLED) {
            page.add(new JLabel("Use Tools → Dependencies to check the bundled engines."));
        } else {
            page.add(backendLabel);
            page.add(field);
            page.add(guidance);
            page.add(runtimeLabel);
            page.add(runtime);
        }
        page.add(new JLabel("Default TCP timeouts on next launch"));
        page.add(timeouts);
        if (!Distribution.BUNDLED && Boolean.getBoolean("cybershield.packaged")) {
            var cuda = new JPanel(new BorderLayout(6,0));
            cuda.add(project);
            cuda.add(selectProject,BorderLayout.EAST);
            page.add(new JLabel("Optional trusted CyberShield project with CUDA builds (restart required)"));
            page.add(cuda);
        }
        page.add(actions);
        page.add(validation);
        DesktopAppearance.polishTables(page);

        String save = "Save settings";
        while (JOptionPane.showOptionDialog(owner, page, "CyberShield settings",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                new String[]{save, "Cancel"}, save) == JOptionPane.OK_OPTION) {
            try {
                IntegerInputs.commit(connect, "Connect timeout");
                IntegerInputs.commit(read, "Read timeout");
                String path=project.getText().strip();
                if (!Distribution.BUNDLED && Boolean.getBoolean("cybershield.packaged") && !path.isEmpty()
                        && (!Path.of(path).isAbsolute() || !ProjectPaths.isProjectRoot(Path.of(path))))
                    throw new IllegalArgumentException("Choose a CyberShield source project or leave blank.");
                DesktopPreferences.saveExecution(backend.getText(), mpj.getText(), (int) connect.getValue(), (int) read.getValue());
                if (!Distribution.BUNDLED) DesktopPreferences.project(path);
                DesktopPreferences.putFlag("dark", theme.getSelectedIndex() == 0);
                DesktopAppearance.applyTheme(owner, workspaces, theme.getSelectedIndex() == 0);
                DesktopAppearance.notifyStatus(workspaces, "Settings saved", false);
                DesktopAppearance.setReducedMotion(motion.isSelected());
                workspaces.repaint();
                return;
            } catch (IllegalArgumentException invalid) {
                validation.setText(invalid.getMessage());
            }
        }
    }

    private static void browse(JTextField backend) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (!backend.getText().isBlank()) {
            try {
                chooser.setCurrentDirectory(Path.of(backend.getText().strip()).toFile());
            } catch (IllegalArgumentException ignored) {
                // The chooser still lets the user replace the invalid entry.
            }
        }
        if (chooser.showOpenDialog(backend) == JFileChooser.APPROVE_OPTION) {
            backend.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }
}
