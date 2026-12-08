package cybershield;

import java.awt.BorderLayout;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.AbstractTableModel;

final class CudaResultsPanel extends JPanel {
    private final ScenarioTableModel model = new ScenarioTableModel();
    private final JTable table = new JTable(model);
    private final JScrollPane tableScroll = new JScrollPane(table);

    CudaResultsPanel() {
        super(new BorderLayout());
        table.setFillsViewportHeight(true);
        table.getAccessibleContext().setAccessibleName("CUDA scenario results");
        add(tableScroll, BorderLayout.CENTER);
    }

    void showResult(CudaResultPresentation view) {
        model.rows = view.rows();
        model.fireTableDataChanged();
    }

    private static final class ScenarioTableModel extends AbstractTableModel {
        private static final String[] HEADERS = {"Containment scenario", "CPU compromised", "GPU compromised"};
        private List<CudaResultPresentation.Row> rows = List.of();

        @Override public int getRowCount() { return rows.size(); }
        @Override public int getColumnCount() { return HEADERS.length; }
        @Override public String getColumnName(int column) { return HEADERS[column]; }
        @Override public Class<?> getColumnClass(int column) {
            return column == 0 ? String.class : Integer.class;
        }

        @Override
        public Object getValueAt(int rowIndex, int column) {
            var row = rows.get(rowIndex);
            return switch (column) {
                case 0 -> row.label();
                case 1 -> row.cpuCompromised();
                case 2 -> row.gpuCompromised();
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
