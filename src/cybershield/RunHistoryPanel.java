package cybershield;

import java.awt.BorderLayout;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;

final class RunHistoryPanel extends JPanel {
    private final HistoryTable simulations = new HistoryTable("Simulation history");
    private final JTabbedPane views = new JTabbedPane();

    RunHistoryPanel() {
        super(new BorderLayout(8, 8));
        views.addTab("Simulations", simulations);
        add(views, BorderLayout.CENTER);
    }

    void display(List<HistoryRecord> records) {
        simulations.show(records);
    }
}
