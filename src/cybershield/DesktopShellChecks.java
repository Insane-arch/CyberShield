package cybershield;

import java.awt.Dimension;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.nio.file.Files;
import java.util.concurrent.atomic.AtomicReference;
import javax.swing.*;

public final class DesktopShellChecks {
    private DesktopShellChecks() {}

    public static void main(String[] args) throws Exception {
        var history = Files.createTempDirectory("cybershield-shell-checks-");
        var window = new AtomicReference<CyberShieldGUI>();
        try {
            SwingUtilities.invokeAndWait(() -> {
                DesktopAppearance.install(false);
                CyberShieldGUI frame = new CyberShieldGUI(new HistoryStore(history));
                window.set(frame);
                frame.setSize(frame.getMinimumSize());
                frame.setVisible(true);
            });
            SwingUtilities.invokeAndWait(() -> verify(window.get()));
        } finally {
            SwingUtilities.invokeAndWait(() -> {
                if (window.get() != null) window.get().dispose();
            });
            Files.deleteIfExists(history);
        }
        System.out.println("Desktop shell checks passed.");
    }

    private static void verify(CyberShieldGUI frame) {
        JTabbedPane tabs = (JTabbedPane) frame.getContentPane();
        var selectedAtLaunch = tabs.getSelectedComponent();
        require(frame.getSize().equals(new Dimension(950, 650)), "Minimum window size");
        for (int index = 0; index < tabs.getTabCount(); index++) {
            int digit = KeyEvent.VK_1 + index;
            var key = KeyStroke.getKeyStroke(digit, InputEvent.ALT_DOWN_MASK);
            Object binding = tabs.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(key);
            require(binding != null && tabs.getMnemonicAt(index) == digit, "Workspace keyboard binding");
            tabs.getActionMap().get(binding).actionPerformed(new ActionEvent(tabs, ActionEvent.ACTION_PERFORMED,
                    Character.toString(digit)));
            frame.validate();
            var active = tabs.getSelectedComponent();
            require(active == tabs.getComponentAt(index) && active.isVisible(), "Mnemonic opens the existing workspace");
            require(active.getWidth() > 500 && active.getHeight() > 450, "Workspace fits minimum window");
            require(tabs.getBoundsAt(index).y + tabs.getBoundsAt(index).height <= tabs.getHeight(),
                    "Sidebar navigation fits minimum window");
        }
        tabs.setSelectedIndex(0);
        frame.validate();
        require(tabs.getSelectedComponent() == selectedAtLaunch, "Navigation retains the network workspace");
        var mode = find(selectedAtLaunch, JComboBox.class, box -> box.getItemCount() > 0);
        var selection = mode.getSelectedItem();
        for (boolean dark : new boolean[]{true, false}) {
            DesktopAppearance.applyTheme(frame, tabs, dark);
            require(tabs.getSelectedComponent() == selectedAtLaunch && selection.equals(mode.getSelectedItem()),
                    "Theme switch preserves workspace and input state");
            require(selectedAtLaunch.getBackground().equals(DesktopAppearance.CANVAS), "Workspace theme refreshed");
            var topology = find(tabs.getComponentAt(2), JComboBox.class,
                    box -> box.getSelectedItem() instanceof CpuWorkload.Topology);
            var metrics = topology.getFontMetrics(topology.getFont());
            require(topology.getPreferredSize().width >= metrics.stringWidth(topology.getSelectedItem().toString()) + 34,
                    "Topology selector has space for arrow and focus ring");
            var section = find(tabs.getComponentAt(3), JPanel.class, panel ->
                    panel.getBorder() instanceof javax.swing.border.CompoundBorder pair
                            && pair.getOutsideBorder() instanceof javax.swing.border.LineBorder);
            var pair = (javax.swing.border.CompoundBorder) section.getBorder();
            var line = (javax.swing.border.LineBorder) pair.getOutsideBorder();
            require(line.getLineColor().equals(DesktopAppearance.BORDER), "Nested panel border follows theme");
            var log = find(tabs.getComponentAt(3), ExecutionLog.class, area -> true);
            require(log.getBackground().equals(DesktopAppearance.SURFACE)
                    && log.getForeground().equals(DesktopAppearance.INK), "Log follows theme");
            require(tabs.getTabCount() == 6, "No duplicate workspaces");
            var table = find(selectedAtLaunch, JTable.class, candidate -> true);
            require(table.getForeground().equals(DesktopAppearance.INK), "Table foreground follows theme");
            require(table.getSelectionForeground().equals(DesktopAppearance.INK), "Selected cells follow theme");
        }
        var diagramView = find(tabs.getSelectedComponent(), NetworkDiagramPanel.class, diagram -> true);
        require(diagramView.getWidth() >= 260 && diagramView.getHeight() >= 125,
                "Topology view fits the minimum window, got " + diagramView.getSize());
        for (Dimension size : new Dimension[]{frame.getMinimumSize(), new Dimension(1280, 720),
                new Dimension(1600, 900), new Dimension(1920, 1080)}) {
            frame.setSize(size);
            tabs.setSelectedIndex(3);
            frame.validate();
            var output = find(tabs.getSelectedComponent(), ExecutionLog.class, log -> true);
            require(output.getVisibleRect().height >= 40, "Distributed output readable at " + size + " got " + output.getVisibleRect());
            if (size.width == 950) require(tabs.getBoundsAt(3).width < 80, "Compact navigation at minimum width");
            tabs.setSelectedIndex(0);
            frame.validate();
            var grid = find(selectedAtLaunch, JTable.class, candidate -> true);
            var header = grid.getTableHeader();
            for (int column = 0; column < grid.getColumnCount(); column++) {
                var cell = header.getDefaultRenderer().getTableCellRendererComponent(grid,
                        grid.getColumnName(column), false, false, -1, column);
                require(cell.getPreferredSize().width <= grid.getColumnModel().getColumn(column).getWidth(),
                        grid.getColumnName(column) + " heading fits at " + size);
            }
        }
        frame.setSize(1280, 850);
        frame.validate();
        require(diagramView.getWidth() >= 400 && diagramView.getHeight() >= 250, "Topology view expands on resize");
        var initialize = find(tabs.getSelectedComponent(), JButton.class, button -> button.getText().equals("Initialize network"));
        initialize.getModel().setRollover(true);
        require(timer(initialize.getUI(), "timer").isRunning() == DesktopAppearance.motionEnabled(),
                "Button rollover respects reduced motion");
        DesktopAppearance.notifyStatus(tabs, "Shell check message", false);
        require("Shell check message".equals(tabs.getAccessibleContext().getAccessibleDescription()),
                "Status message is exposed to assistive technology");
        require(timer(tabs.getUI(), "statusTimer").isRunning(), "Status timeout starts");
        frame.dispose();
        require(!timer(initialize.getUI(), "timer").isRunning(), "Button timer stops on disposal");
        require(!timer(tabs.getUI(), "animator").isRunning() && !timer(tabs.getUI(), "resizeTimer").isRunning()
                && !timer(tabs.getUI(), "statusTimer").isRunning(), "Shell timers stop on disposal");

        var diagram = new NetworkDiagramPanel() {
            @Override public boolean isShowing() { return true; }
        };
        var network = new Network(3);
        network.getComputer(1).compromise();
        diagram.showNetwork(network, "Chain");
        require(timer(NetworkDiagramPanel.class, diagram, "animation").isRunning() == DesktopAppearance.motionEnabled(),
                "Propagation starts only when motion is enabled");
        if (Boolean.getBoolean("cybershield.reduceMotion")) {
            require(!DesktopAppearance.motionEnabled(), "Launch option disables motion");
        }
        diagram.removeNotify();
        require(!timer(NetworkDiagramPanel.class, diagram, "animation").isRunning(), "Diagram timer stops on removal");
    }

    private static <T extends java.awt.Component> T find(java.awt.Component component, Class<T> type,
            java.util.function.Predicate<T> match) {
        if (type.isInstance(component) && match.test(type.cast(component))) return type.cast(component);
        if (component instanceof java.awt.Container container) {
            for (var child : container.getComponents()) {
                T found = find(child, type, match);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static Timer timer(Object owner, String name) {
        return timer(owner.getClass(), owner, name);
    }

    private static Timer timer(Class<?> type, Object owner, String name) {
        try {
            var field = type.getDeclaredField(name);
            field.setAccessible(true);
            return (Timer) field.get(owner);
        } catch (ReflectiveOperationException error) {
            throw new AssertionError("Expected a Swing timer for " + name, error);
        }
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
