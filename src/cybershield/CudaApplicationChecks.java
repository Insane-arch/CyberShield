package cybershield;

import java.awt.Component;
import java.awt.Container;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import javax.swing.JButton;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;

public final class CudaApplicationChecks {
    private CudaApplicationChecks() {}

    public static void main(String[] args) throws Exception {
        checkSimulationWorkspace();
        System.out.println("CUDA application checks passed.");
    }

    private static void checkSimulationWorkspace() throws Exception {
        var window = onEdt(CyberShieldGUI::new);
        try {
            var run = onEdt(() -> {
                var navigation = (JTabbedPane) window.getContentPane();
                require(navigation.getTitleAt(0).equals("Network simulation"), "CPU workspace entry");
                var workspace = (CudaSimulationPanel) tab(navigation, "CUDA / GPU");
                var button = button(workspace, "Run CUDA");
                button.doClick(0);
                require(!button.isEnabled(), "CUDA work runs with controls disabled");
                return button;
            });
            await(() -> run.isEnabled());
            onEdt(() -> {
                var workspace = (CudaSimulationPanel) tab((JTabbedPane) window.getContentPane(), "CUDA / GPU");
                var table = find(workspace, JTable.class, candidate ->
                        "CUDA scenario results".equals(candidate.getAccessibleContext().getAccessibleName()));
                require(table.getRowCount() == 4 && table.getValueAt(0, 1).equals(100)
                        && table.getValueAt(0, 2).equals(100), "all native scenario rows show verified CPU/GPU totals");
                return null;
            });
        } finally {
            onEdt(() -> {
                window.dispose();
                return null;
            });
        }
    }

    private static Component tab(JTabbedPane tabs, String title) {
        int index = tabs.indexOfTab(title);
        require(index >= 0, "missing tab " + title);
        return tabs.getComponentAt(index);
    }

    private static JButton button(Container parent, String title) {
        return find(parent, JButton.class, button -> title.equals(button.getText()));
    }

    private static <T extends Component> T find(Container parent, Class<T> type, Predicate<T> matches) {
        T match = locate(parent, type, matches);
        require(match != null, "missing " + type.getSimpleName());
        return match;
    }

    private static <T extends Component> T locate(Container parent, Class<T> type, Predicate<T> matches) {
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child) && matches.test(type.cast(child))) {
                return type.cast(child);
            }
            if (child instanceof Container container) {
                T match = locate(container, type, matches);
                if (match != null) {
                    return match;
                }
            }
        }
        return null;
    }

    private static void await(Callable<Boolean> condition) throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        do {
            if (onEdt(condition)) {
                return;
            }
            Thread.sleep(20);
        } while (System.nanoTime() < deadline);
        throw new AssertionError("Timed out waiting for CUDA application update.");
    }

    private static <T> T onEdt(Callable<T> work) throws Exception {
        var task = new FutureTask<>(work);
        SwingUtilities.invokeAndWait(task);
        return task.get();
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
