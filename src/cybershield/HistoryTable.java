package cybershield;

import java.awt.BorderLayout;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;
import java.util.Set;
import javax.swing.JPanel;
import javax.swing.JLabel;
import javax.swing.BorderFactory;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.ListSelectionModel;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;

final class HistoryTable extends JPanel {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM)
            .withZone(ZoneId.systemDefault());
    private final Set<HistoryRecord.Kind> kinds;
    private final Rows model = new Rows();
    private final JTable table = new JTable(model);
    private final JLabel empty = new JLabel("No saved runs");

    HistoryTable(String name, Set<HistoryRecord.Kind> kinds) {
        super(new BorderLayout());
        this.kinds = Set.copyOf(kinds);
        table.getAccessibleContext().setAccessibleName(name);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.getRowSorter().setSortKeys(List.of(new javax.swing.RowSorter.SortKey(0, javax.swing.SortOrder.DESCENDING)));
        table.getColumnModel().getColumn(0).setPreferredWidth(140);
        table.getColumnModel().getColumn(3).setPreferredWidth(165);
        table.setDefaultRenderer(Instant.class, new DefaultTableCellRenderer() {
            @Override protected void setValue(Object value) {
                setText(value == null ? "" : DATE.format((Instant) value));
            }
        });
        table.setFillsViewportHeight(true);
        empty.setForeground(DesktopAppearance.MUTED);
        empty.setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        add(empty, BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
    }

    void show(List<HistoryRecord> entries, boolean filtered) {
        HistoryRecord previous = selected();
        model.records = entries.stream().filter(entry -> kinds.contains(entry.kind())).toList();
        model.fireTableDataChanged();
        empty.setText(filtered ? "No runs match these filters" : "No saved runs of this type");
        empty.setVisible(model.records.isEmpty());
        if (previous == null) return;
        for (int index = 0; index < model.records.size(); index++) {
            if (model.records.get(index).id().equals(previous.id())) {
                int viewRow = table.convertRowIndexToView(index);
                table.setRowSelectionInterval(viewRow, viewRow);
                break;
            }
        }
    }

    HistoryRecord selected() {
        int selected = table.getSelectedRow();
        return selected < 0 ? null : model.records.get(table.convertRowIndexToModel(selected));
    }

    void onSelection(Runnable action) {
        table.getSelectionModel().addListSelectionListener(event -> {
            if (!event.getValueIsAdjusting()) {
                action.run();
            }
        });
    }

    private static final class Rows extends AbstractTableModel {
        private static final String[] COLUMNS = {"Completed", "Kind", "Workspace", "Execution", "Result rows"};
        private List<HistoryRecord> records = List.of();

        @Override public int getRowCount() { return records.size(); }
        @Override public int getColumnCount() { return COLUMNS.length; }
        @Override public String getColumnName(int column) { return COLUMNS[column]; }
        @Override public Class<?> getColumnClass(int column) {
            return switch (column) {
                case 0 -> Instant.class;
                case 4 -> Integer.class;
                default -> String.class;
            };
        }

        @Override public Object getValueAt(int row, int column) {
            HistoryRecord item = records.get(row);
            return switch (column) {
                case 0 -> item.completedAt();
                case 1 -> switch (item.kind()) {
                    case SIMULATION -> "Simulation";
                    case BENCHMARK -> "Benchmark";
                    case COMPARISON -> "Comparison";
                };
                case 2 -> item.workspace();
                case 3 -> item.execution();
                case 4 -> item.resultRows();
                default -> throw new IndexOutOfBoundsException(column);
            };
        }
    }
}
