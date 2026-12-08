package cybershield;

import java.awt.Dimension;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import javax.swing.JFrame;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

public final class LocalApplicationChecks {
    private LocalApplicationChecks() {}

    public static void main(String[] args) throws Exception {
        window();
        System.out.println("Local desktop checks passed.");
    }

    private static void window() throws Exception {
        var store = new HistoryStore(Files.createTempDirectory("cybershield-window-"));
        onEdt(() -> {
            var frame = new CyberShieldGUI(store);
            try {
                frame.addNotify();
                frame.validate();
                require(frame.isDisplayable(), "Root frame initialized");
                require(frame.getDefaultCloseOperation() == JFrame.DO_NOTHING_ON_CLOSE, "Controlled shutdown path");
                require(frame.getMinimumSize().equals(new Dimension(950, 650)), "Defined desktop minimum");
                require(frame.getContentPane() instanceof JTabbedPane, "Application navigation mounted");
                verifyNavigation((JTabbedPane) frame.getContentPane());
            } finally {
                frame.dispose();
            }
            return null;
        });
    }

    private static void verifyNavigation(JTabbedPane navigation) {
        var expected = List.of("Network simulation", "CUDA / GPU", "CPU parallelism", "Distributed",
                "Performance comparison", "History and reports");
        require(navigation.getTabCount() == expected.size(), "Every workspace is mounted");
        require(navigation.getSelectedIndex() == 0, "Network simulation opens first");
        for (int index = 0; index < expected.size(); index++) {
            require(navigation.getTitleAt(index).equals(expected.get(index)), "Workspace title " + expected.get(index));
            navigation.setSelectedIndex(index);
            require(navigation.getSelectedComponent() == navigation.getComponentAt(index) && navigation.getSelectedComponent().isVisible(),
                    "Selected workspace is displayed: " + expected.get(index));
        }
        navigation.setSelectedIndex(0);
    }

    private static <T> T onEdt(Callable<T> action) throws Exception {
        var task = new FutureTask<>(action);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static void require(boolean condition, String name) {
        if (!condition) {
            throw new AssertionError(name);
        }
    }
}
