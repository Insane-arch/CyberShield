package cybershield;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

/** Borderless mode on the current monitor. All transitions run on the EDT. */
final class DesktopFullscreen extends ComponentAdapter implements KeyEventDispatcher {
    private final JFrame frame;
    private final JMenuItem maximize;
    private final JCheckBoxMenuItem menu = new JCheckBoxMenuItem("Fullscreen");
    private final JButton button = new JButton();
    private Rectangle normal;
    private int state;
    private boolean transitioning;
    private static final String CHANGING = "cybershield.redecorating";

    static boolean changing(Component child) {
        JRootPane root = SwingUtilities.getRootPane(child);
        return root != null && Boolean.TRUE.equals(root.getClientProperty(CHANGING));
    }

    static void install(JFrame frame, JMenuBar bar, JMenu view, JMenuItem maximize) {
        new DesktopFullscreen(frame, bar, view, maximize);
    }

    private DesktopFullscreen(JFrame frame, JMenuBar bar, JMenu view, JMenuItem maximize) {
        this.frame = frame;
        this.maximize = maximize;
        normal = frame.getBounds();
        frame.addComponentListener(this);
        menu.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_F11, 0));
        menu.addActionListener(e -> toggle());
        view.add(menu);
        new DesktopCommands(frame, (JTabbedPane) frame.getContentPane(), menu);
        button.setIcon(new Icon() {
            public int getIconWidth() { return 16; }
            public int getIconHeight() { return 16; }
            public void paintIcon(Component c, Graphics g, int x, int y) {
                g.setColor(DesktopAppearance.INK);
                for (int dx : new int[]{-1, 1}) for (int dy : new int[]{-1, 1}) {
                    int d = frame.isUndecorated() ? 2 : 6;
                    int length = 8 - 2 * d;
                    int a = x + 8 + dx * d, b = y + 8 + dy * d;
                    g.drawLine(a, b, a + dx * length, b);
                    g.drawLine(a, b, a, b + dy * length);
                }
            }
        });
        button.setBorder(BorderFactory.createEmptyBorder(4, 10, 4, 10));
        button.addActionListener(e -> toggle());
        bar.add(Box.createHorizontalGlue());
        bar.add(button);
        updateControls();
        // Intercept Escape before focused controls such as the network canvas.
        var keys = KeyboardFocusManager.getCurrentKeyboardFocusManager();
        if (frame.isDisplayable()) keys.addKeyEventDispatcher(this);
        frame.addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.DISPLAYABILITY_CHANGED) == 0) return;
            if (frame.isDisplayable()) keys.addKeyEventDispatcher(this);
            else keys.removeKeyEventDispatcher(this);
        });
    }

    private void updateControls() {
        boolean full = frame.isUndecorated();
        maximize.setEnabled(!full);
        menu.setSelected(full);
        String hint = full ? "Exit fullscreen (F11 or Esc)" : "Enter fullscreen (F11)";
        button.setToolTipText(hint);
        button.getAccessibleContext().setAccessibleName(hint);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        if (e.getID() != KeyEvent.KEY_PRESSED || e.getKeyCode() != KeyEvent.VK_ESCAPE
                || !frame.isUndecorated() || !frame.isFocused() || !frame.isEnabled()) return false;
        e.consume();
        toggle();
        return true;
    }

    @Override public void componentMoved(ComponentEvent e) { remember(); }
    @Override public void componentResized(ComponentEvent e) { remember(); }

    private void remember() {
        if (!transitioning && !frame.isUndecorated() && frame.getExtendedState() == Frame.NORMAL)
            normal = frame.getBounds();
    }

    private void toggle() {
        if (transitioning) return;
        boolean enter = !frame.isUndecorated();
        if (enter) {
            remember();
            state = frame.getExtendedState();
        }
        Rectangle target = enter ? frame.getGraphicsConfiguration().getBounds() : normal;
        Component focus = frame.getFocusOwner();
        transitioning = true;
        frame.getRootPane().putClientProperty(CHANGING, true);
        try {
            // Swing only permits changing decorations while the native peer is absent.
            frame.dispose();
            frame.setExtendedState(Frame.NORMAL);
            frame.setUndecorated(enter);
            frame.setBounds(target);
            if (!enter) frame.setExtendedState(state);
            updateControls();
            frame.setVisible(true);
            if (focus != null) focus.requestFocusInWindow();
        } finally {
            frame.getRootPane().putClientProperty(CHANGING, null);
            transitioning = false;
        }
    }
}
