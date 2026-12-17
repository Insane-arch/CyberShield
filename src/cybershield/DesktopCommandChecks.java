package cybershield;

import java.awt.*;
import java.nio.file.Files;
import javax.swing.*;

public final class DesktopCommandChecks {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        var store = new HistoryStore(Files.createTempDirectory("commands"));
        var window = new CyberShieldGUI[1];
        try {
            SwingUtilities.invokeAndWait(() -> {
                DesktopAppearance.install(true);
                window[0] = new CyberShieldGUI(store);
                window[0].setVisible(true);
            });
            SwingUtilities.invokeAndWait(() -> {
                JFrame frame = window[0];
                var tabs = (JTabbedPane) frame.getContentPane();
                var commands = (DesktopCommands) tabs.getClientProperty("commands");
                check(commands.commands("cpu benchmark").stream().anyMatch(c -> c.name().contains("Run CPU benchmark")), "Benchmark");
                check(commands.commands("save report").isEmpty(), "No export without selection");
                check(commands.commands("open").size() >= 6, "Workspace commands");
                commands.commands("open CPU parallelism").getFirst().run().run();
                check(tabs.getSelectedIndex() == 2, "Navigation");
                var panel = (JPanel) tabs.getSelectedComponent();
                Component header = ((BorderLayout) panel.getLayout()).getLayoutComponent(BorderLayout.NORTH);
                commands.commands("focus results").getFirst().run().run();
                check(!header.isVisible(), "Focus");
                commands.commands("focus results").getFirst().run().run();
                check(header.isVisible(), "Restore");
                tabs.setSelectedIndex(0);
                commands.commands("presentation").getFirst().run().run();
                check(frame.isUndecorated(), "Presentation");
                for (int i=1; i<6; i++) tabs.setSelectedIndex(i);
                commands.commands("presentation").getFirst().run().run();
                check(!frame.isUndecorated() && header.isVisible(), "Presentation restored");
            });
        } finally {
            SwingUtilities.invokeAndWait(() -> window[0].dispose());
        }
        System.out.println("Desktop command checks passed.");
    }
}
