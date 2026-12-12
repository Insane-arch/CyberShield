package cybershield;

import java.awt.BorderLayout;
import java.util.List;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JSplitPane;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;

final class CudaResultsPanel extends JPanel {
    private final ScenarioTableModel model = new ScenarioTableModel();
    private final JTable table = new JTable(model);
    private final JScrollPane tableScroll = new JScrollPane(table);
    private final NetworkDiagramPanel diagram = new NetworkDiagramPanel();
    private final JScrollPane diagramScroll = new JScrollPane(diagram);
    private final JProgressBar coverage = new JProgressBar();
    private final JPanel diagramView = new JPanel(new BorderLayout());
    private final JLabel chainSummary = new JLabel("Select a result to view the final chain.", SwingConstants.CENTER);
    private final JLabel workloadSummary = new JLabel("Run a CUDA comparison to see results.");
    private CudaSimulationConfig configuration;

    CudaResultsPanel() {
        super(new BorderLayout());
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName("CUDA scenario results");
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                updateDiagram();
            }
        });
        diagramView.add(chainSummary, BorderLayout.NORTH);
        diagramView.add(diagramScroll, BorderLayout.CENTER);
        coverage.setStringPainted(true);
        var split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, tableScroll, diagramView);
        split.setResizeWeight(0.25);
        split.setDividerLocation(140);
        add(workloadSummary, BorderLayout.NORTH);
        add(split, BorderLayout.CENTER);
    }

    void showResult(CudaResultPresentation view) {
        configuration = view.configuration();
        model.rows = view.rows();
        model.fireTableDataChanged();
        long verified = view.rows().stream().filter(row -> row.statesMatch() && row.expectedStatesMatch()).count();
        workloadSummary.setText(verified + " of " + view.rows().size() + " scenarios verified ? "
                + configuration.computers() + " computers · " + configuration.steps()
                + " steps · " + configuration.blockSize() + " threads per block");
        table.setRowSelectionInterval(0, 0);
        updateDiagram();
    }

    void clearResult() {
        configuration = null;
        model.rows = List.of();
        model.fireTableDataChanged();
        workloadSummary.setText("Run a CUDA comparison to see results.");
        updateDiagram();
    }

    private void updateDiagram() {
        int selected = table.getSelectedRow();
        if (selected < 0) {
            diagram.clearNetwork();
            installDiagram(diagramScroll);
            chainSummary.setText("Select a result to view the final chain.");
            return;
        }
        var row = model.rows.get(table.convertRowIndexToModel(selected));
        if (!row.statesMatch() || !row.expectedStatesMatch()) {
            diagram.clearNetwork();
            installDiagram(diagramScroll);
            chainSummary.setText("Final chain unavailable for an unverified result.");
            return;
        }
        int count = configuration.computers();
        int middle = configuration.middleComputer();
        String defence = switch (row.scenario()) {
            case NO_DEFENCE -> "No defence";
            case ISOLATE_SOURCE -> "Computer 1 isolated";
            case ISOLATE_MIDDLE -> "Computer " + middle + " isolated";
            case PROTECT_MIDDLE -> "Computer " + middle + " protected";
        };
        chainSummary.setText("Final chain: " + row.gpuCompromised() + " of " + count
                + " computers compromised. " + defence);
        if (count > NetworkDiagramPanel.MAX_VISIBLE_COMPUTERS) {
            diagram.clearNetwork();
            coverage.setMaximum(count);
            coverage.setValue(row.gpuCompromised());
            coverage.setString("Compromised prefix: computers 1 to " + row.gpuCompromised());
            installDiagram(coverage);
            return;
        }
        int scenario = switch (row.scenario()) {
            case NO_DEFENCE, ISOLATE_MIDDLE -> NetworkFactory.NO_DEFENCE;
            case ISOLATE_SOURCE -> NetworkFactory.ISOLATION;
            case PROTECT_MIDDLE -> NetworkFactory.PROTECTION;
        };
        var network = NetworkFactory.createChainScenario(count, scenario);
        if (row.scenario() == CudaSimulationResult.Scenario.ISOLATE_MIDDLE) {
            network.getComputer(middle).isolate();
        }
        for (int id = 2; id <= row.gpuCompromised(); id++) {
            network.getComputer(id).compromise();
        }
        diagram.showNetwork(network, "Chain");
        installDiagram(diagramScroll);
    }

    private void installDiagram(java.awt.Component component) {
        var layout = (BorderLayout) diagramView.getLayout();
        var previous = layout.getLayoutComponent(BorderLayout.CENTER);
        if (previous == component) {
            return;
        }
        if (previous != null) {
            diagramView.remove(previous);
        }
        diagramView.add(component, BorderLayout.CENTER);
        diagramView.revalidate();
        diagramView.repaint();
    }

    private static final class ScenarioTableModel extends AbstractTableModel {
        private static final String[] HEADERS = {
                "Containment scenario", "CPU compromised", "GPU compromised", "CPU/GPU states",
                "Expected states"
        };
        private List<CudaResultPresentation.Row> rows = List.of();

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return HEADERS.length; }
        @Override public String getColumnName(int column) { return HEADERS[column]; }
        @Override public Class<?> getColumnClass(int column) {
            return column == 1 || column == 2 ? Integer.class : String.class;
        }

        @Override
        public Object getValueAt(int rowIndex, int column) {
            var row = rows.get(rowIndex);
            return switch (column) {
                case 0 -> row.label();
                case 1 -> row.cpuCompromised();
                case 2 -> row.gpuCompromised();
                case 3 -> row.statesMatch() ? "Match" : "Mismatch";
                case 4 -> row.expectedStatesMatch() ? "Pass" : "Fail";
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
