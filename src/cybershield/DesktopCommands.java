package cybershield;

import java.awt.*;
import java.awt.event.*;
import java.util.*;
import java.util.List;
import javax.swing.*;
import javax.swing.event.*;

final class DesktopCommands {
    record Command(String name, Runnable run) {
        public String toString() { return name; }
    }
    private final JFrame frame;
    private final JTabbedPane tabs;
    private final JMenu tools;
    private final JCheckBoxMenuItem focus = new JCheckBoxMenuItem("Focus results");
    private final JCheckBoxMenuItem present = new JCheckBoxMenuItem("Presentation");
    private final JCheckBoxMenuItem fullscreen;
    private final List<Runnable> restore = new ArrayList<>();
    private boolean entered, previousFocus;

    DesktopCommands(JFrame frame, JTabbedPane tabs, JCheckBoxMenuItem fullscreen) {
        tabs.putClientProperty("commands", this);
        this.frame = frame;
        this.tabs = tabs;
        this.fullscreen = fullscreen;
        tools = frame.getJMenuBar().getMenu(0);
        JMenuItem search = new JMenuItem("Search commands…");
        search.setAccelerator(KeyStroke.getKeyStroke("ctrl K"));
        search.addActionListener(e -> show());
        tools.insert(search, 0);
        JMenu view = frame.getJMenuBar().getMenu(2);
        focus.setAccelerator(KeyStroke.getKeyStroke("ctrl shift F"));
        focus.addActionListener(e -> layout());
        present.setAccelerator(KeyStroke.getKeyStroke("ctrl shift P"));
        present.addActionListener(e -> {
            if (present.isSelected()) {
                previousFocus = focus.isSelected();
                entered = !fullscreen.isSelected();
                if (entered) fullscreen.doClick(0);
                focus.setSelected(true);
                focus.setEnabled(false);
                layout();
            } else {
                endPresentation();
                if (entered && fullscreen.isSelected()) fullscreen.doClick(0);
            }
        });
        fullscreen.addItemListener(e -> {
            if (!fullscreen.isSelected() && present.isSelected()) endPresentation();
        });
        view.add(focus);
        view.add(present);
        tabs.addChangeListener(e -> layout());
        JPopupMenu popup = new JPopupMenu();
        for (var item : List.of(search, focus, present)) {
            popup.add(item.getText()).addActionListener(e -> item.doClick(0));
        }
        tabs.setComponentPopupMenu(popup);
    }

    private void endPresentation() {
        present.setSelected(false);
        focus.setEnabled(true);
        focus.setSelected(previousFocus);
        layout();
    }

    private void layout() {
        restore.forEach(Runnable::run);
        restore.clear();
        if (focus.isSelected() && tabs.getSelectedComponent() instanceof JPanel panel
                && panel.getLayout() instanceof BorderLayout border) {
            Component header = border.getLayoutComponent(BorderLayout.NORTH);
            if (header != null && header.isVisible()) {
                header.setVisible(false);
                restore.add(() -> header.setVisible(true));
            }
            if (border.getLayoutComponent(BorderLayout.CENTER) instanceof JSplitPane split
                    && tabs.getSelectedIndex() == 0) {
                int divider = split.getDividerLocation(), width = split.getDividerSize();
                split.getLeftComponent().setVisible(false);
                split.setDividerSize(0);
                split.setDividerLocation(0);
                restore.add(() -> {
                    split.getLeftComponent().setVisible(true);
                    split.setDividerSize(width);
                    split.setDividerLocation(divider);
                });
            }
            if (present.isSelected()) enlarge(panel);
        }
        DesktopAppearance.compact(tabs, present.isSelected() || DesktopPreferences.flag("compact"));
        tabs.revalidate();
        tabs.repaint();
    }

    private void enlarge(Component c) {
        if (c instanceof JTable table) {
            int height = table.getRowHeight();
            table.setRowHeight(Math.max(38, height));
            restore.add(() -> table.setRowHeight(height));
        }
        if (c instanceof JTable || c instanceof JLabel || c instanceof JTextArea) {
            Font font = c.getFont();
            c.setFont(font.deriveFont(Math.max(16f, font.getSize2D())));
            restore.add(() -> c.setFont(font));
        }
        if (c instanceof Container group) for (Component child : group.getComponents()) enlarge(child);
    }

    List<Command> commands(String search) {
        var all = new ArrayList<Command>();
        for (int i = 0; i < tabs.getTabCount(); i++) {
            int index = i;
            all.add(new Command("Open   /   " + tabs.getTitleAt(i), () -> tabs.setSelectedIndex(index)));
            collect(tabs.getComponentAt(i), i, all);
        }
        var bar = frame.getJMenuBar();
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu menu = bar.getMenu(i);
            if (menu == null) continue;
            for (Component entry : menu.getMenuComponents())
                if (entry instanceof JMenuItem item && item.isEnabled() && !"Search commands…".equals(item.getText()))
                    all.add(new Command(menu.getText() + "   /   " + item.getText(), () -> item.doClick(0)));
        }
        for (boolean dark : new boolean[]{true, false})
            all.add(new Command("Theme   /   " + (dark ? "Obsidian" : "Porcelain"), () -> {
                DesktopPreferences.putFlag("dark", dark);
                DesktopAppearance.applyTheme(frame, tabs, dark);
                layout();
            }));
        String[] words = search.strip().toLowerCase(Locale.ROOT).split("\\s+");
        return all.stream().filter(c -> Arrays.stream(words).allMatch(c.name().toLowerCase(Locale.ROOT)::contains)).toList();
    }

    private void collect(Component c, int index, List<Command> items) {
        if (c instanceof JButton button && button.getText() != null && button.isEnabled()
                && button.getText().matches("Worker diagnostics|Execution advisor|Initialize network|Next step|Run.*|Pause|Reset|Application overview|Update network.*|Export.*|Save report.*|Preview|Reload history|Cancel.*")) {
            items.add(new Command(tabs.getTitleAt(index) + "   /   " + button.getText(), () -> {
                if (!button.isEnabled()) return;
                if (focus.isSelected() && focus.isEnabled()) focus.doClick(0);
                for (Component child = button; child != tabs && child.getParent() != null; child = child.getParent())
                    if (child.getParent() instanceof JTabbedPane parent) parent.setSelectedComponent(child);
                button.doClick(0);
            }));
        }
        if (c instanceof Container parent) for (Component child : parent.getComponents()) collect(child, index, items);
    }

    void show() {
        JDialog dialog = new JDialog(frame, "Commands", true);
        dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        var search = new JTextField();
        search.getAccessibleContext().setAccessibleName("Search commands");
        var list = new JList<Command>();
        list.setFixedCellHeight(34);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        var hint = new JLabel("Type to filter    /    ↑ ↓ select    /    Enter run    /    Esc close");
        Runnable filter = () -> {
            list.setListData(commands(search.getText()).toArray(Command[]::new));
            if (list.getModel().getSize() > 0) list.setSelectedIndex(0);
            hint.setText(list.isSelectionEmpty() ? "No enabled command matches. Try a workspace name." :
                    "↑ ↓ select    /    Enter run    /    Esc close");
        };
        filter.run();
        search.getDocument().addDocumentListener(new DocumentListener() {
            public void changedUpdate(DocumentEvent e) { filter.run(); }
            public void insertUpdate(DocumentEvent e) { filter.run(); }
            public void removeUpdate(DocumentEvent e) { filter.run(); }
        });
        Runnable execute = () -> {
            Command action = list.getSelectedValue();
            if (action == null || !dialog.isShowing()) return;
            dialog.dispose();
            SwingUtilities.invokeLater(action.run());
        };
        for (int delta : new int[]{-1,1})
            search.registerKeyboardAction(e -> {
                int next = list.getSelectedIndex() + delta;
                if (next >= 0 && next < list.getModel().getSize()) {
                    list.setSelectedIndex(next);
                    list.ensureIndexIsVisible(next);
                }
            }, KeyStroke.getKeyStroke(delta < 0 ? "UP" : "DOWN"), JComponent.WHEN_FOCUSED);
        search.addActionListener(e -> execute.run());
        list.registerKeyboardAction(e -> execute.run(), KeyStroke.getKeyStroke("ENTER"), JComponent.WHEN_FOCUSED);
        list.addMouseListener(new MouseAdapter() {
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && list.getSelectedIndex() >= 0
                        && list.getCellBounds(list.getSelectedIndex(), list.getSelectedIndex()).contains(e.getPoint())) execute.run();
            }
        });
        dialog.getRootPane().registerKeyboardAction(e -> dialog.dispose(), KeyStroke.getKeyStroke("ESCAPE"),
                JComponent.WHEN_IN_FOCUSED_WINDOW);
        var page = new JPanel(new BorderLayout(0,10));
        page.setBorder(BorderFactory.createEmptyBorder(16,16,16,16));
        page.add(search, BorderLayout.NORTH);
        page.add(new JScrollPane(list));
        page.add(hint, BorderLayout.SOUTH);
        DesktopAppearance.polishTables(page);
        dialog.setContentPane(page);
        dialog.setSize(570,425);
        dialog.setLocationRelativeTo(frame);
        dialog.setVisible(true);
    }
}
