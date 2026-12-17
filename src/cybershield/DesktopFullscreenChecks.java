package cybershield;

import java.awt.*;
import java.awt.event.*;
import java.nio.file.Files;
import javax.swing.*;

public final class DesktopFullscreenChecks {
    private static JFrame frame;
    private static JTabbedPane tabs;
    private static final Rectangle WINDOW = new Rectangle(32, 24, 1024, 660);

    private static void require(boolean ok, String message) {
        if (!ok) throw new AssertionError(message + " " + frame.getBounds() + " state=" + frame.getExtendedState());
    }

    private static JButton button(Container parent, String text) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JButton button && text.equals(button.getText())) return button;
            if (child instanceof Container nested) {
                JButton found = button(nested, text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void key(int code) {
        var focus = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        var event = new KeyEvent(tabs, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED);
        focus.dispatchEvent(event);
        require(event.isConsumed(), "Unhandled key " + code);
    }

    private static void settle() throws Exception {
        Toolkit.getDefaultToolkit().sync();
        Thread.sleep(350);
        SwingUtilities.invokeAndWait(() -> {});
    }

    private static void checkModalEscape() {
        JButton toggle = java.util.Arrays.stream(frame.getJMenuBar().getComponents())
                .filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(b -> b.getToolTipText() != null && b.getToolTipText().contains("F11"))
                .findFirst().orElseThrow();
        toggle.doClick(0);
        require(frame.isUndecorated() && toggle.getToolTipText().contains("Esc"), "Fullscreen control");
        var dialog = new JDialog(frame, "Modal keyboard check", true);
        var field = new JTextField(20);
        dialog.add(field);
        dialog.pack();
        dialog.setLocationRelativeTo(frame);
        dialog.addWindowFocusListener(new WindowAdapter() {
            @Override public void windowGainedFocus(WindowEvent event) {
                KeyboardFocusManager.getCurrentKeyboardFocusManager().dispatchEvent(
                        new KeyEvent(field, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0,
                                KeyEvent.VK_ESCAPE, KeyEvent.CHAR_UNDEFINED));
                field.putClientProperty("tested", true);
                dialog.dispose();
            }
        });
        var timeout = new Timer(4000, e -> dialog.dispose());
        timeout.setRepeats(false);
        timeout.start();
        try {
            dialog.setVisible(true);
            require(Boolean.TRUE.equals(field.getClientProperty("tested")), "Modal dialog did not receive focus");
            require(frame.isUndecorated(), "Escape escaped the modal dialog");
            toggle.doClick(0);
            require(!frame.isUndecorated() && frame.getBounds().equals(WINDOW), "Toolbar restoration");
            require(java.util.Arrays.stream(Frame.getFrames())
                    .filter(f -> f instanceof CyberShieldGUI && f.isDisplayable()).count() == 1,
                    "Single application window");
        } finally {
            timeout.stop();
            dialog.dispose();
        }
    }

    public static void main(String[] args) throws Exception {
        var history = Files.createTempDirectory("fullscreen-checks");
        try {
            SwingUtilities.invokeAndWait(() -> {
                DesktopAppearance.install(true);
                frame = new CyberShieldGUI(new HistoryStore(history));
                tabs = (JTabbedPane) frame.getContentPane();
                frame.setBounds(WINDOW);
                frame.setVisible(true);
            });
            settle();
            SwingUtilities.invokeAndWait(() -> button(tabs, "Initialize network").doClick(0));
            settle();
            for (int i = 0; i < tabs.getTabCount(); i++) {
                int index = i;
                if (i == 3) {
                    SwingUtilities.invokeAndWait(() -> frame.setExtendedState(Frame.MAXIMIZED_BOTH));
                    settle();
                }
                SwingUtilities.invokeAndWait(() -> {
                    tabs.setSelectedIndex(index);
                    if (index == 0) button(tabs, "Run").doClick(0);
                    key(KeyEvent.VK_F11);
                });
                settle();
                SwingUtilities.invokeAndWait(() -> {
                    require(frame.isUndecorated() && frame.getBounds().equals(frame.getGraphicsConfiguration().getBounds()),
                            "Fullscreen on workspace " + index);
                    Component selected = tabs.getSelectedComponent();
                    if (index == 0 || index == 4) DesktopAppearance.applyTheme(frame, tabs, index == 4);
                    require(tabs.getSelectedComponent() == selected, "Workspace changed");
                    key(index % 2 == 0 ? KeyEvent.VK_ESCAPE : KeyEvent.VK_F11);
                });
                settle();
                SwingUtilities.invokeAndWait(() -> {
                    if (index == 0) {
                        JButton pause = button(tabs, "Pause");
                        require(pause.isEnabled(), "Simulation stopped during theme or fullscreen change");
                        pause.doClick(0);
                    }
                    require(!frame.isUndecorated() && frame.isShowing(), "Decorations missing");
                    require(index < 3 ? WINDOW.equals(frame.getBounds()) : frame.getExtendedState() == Frame.MAXIMIZED_BOTH,
                            "Failed to restore workspace " + index);
                });
            }
            SwingUtilities.invokeAndWait(() -> frame.setExtendedState(Frame.NORMAL));
            settle();
            SwingUtilities.invokeAndWait(() -> require(WINDOW.equals(frame.getBounds()), "Lost pre-maximize bounds"));
            SwingUtilities.invokeAndWait(DesktopFullscreenChecks::checkModalEscape);
        } finally {
            SwingUtilities.invokeAndWait(() -> { if (frame != null) frame.dispose(); });
            Files.deleteIfExists(history);
        }
        System.out.println("Fullscreen checks passed for all six workspaces.");
    }
}
