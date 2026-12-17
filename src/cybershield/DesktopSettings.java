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
        JCheckBox dark = new JCheckBox("Obsidian (uncheck for Porcelain on next launch)", DesktopPreferences.flag("dark"));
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

        JButton defaults = new JButton("Restore defaults");
        defaults.addActionListener(event -> {
            dark.setSelected(true);
            motion.setSelected(Boolean.getBoolean("cybershield.reduceMotion"));
            backend.setText("");
        });
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEADING, 0, 0));
        actions.add(defaults);
        JLabel validation = new JLabel(" ");
        validation.setForeground(DesktopAppearance.ERROR);
        JPanel page = new JPanel(new GridLayout(0, 1, 0, 6));
        page.add(dark);
        page.add(motion);
        page.add(backendLabel);
        page.add(field);
        page.add(guidance);
        page.add(actions);
        page.add(validation);
        DesktopAppearance.polishTables(page);

        String save = "Save settings";
        while (JOptionPane.showOptionDialog(owner, page, "CyberShield settings",
                JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE, null,
                new String[]{save, "Cancel"}, save) == JOptionPane.OK_OPTION) {
            try {
                DesktopPreferences.setBackendDirectory(backend.getText());
                DesktopPreferences.putFlag("dark", dark.isSelected());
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
