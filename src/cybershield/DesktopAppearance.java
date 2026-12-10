package cybershield;

import java.awt.*;
import java.nio.file.*;
import javax.swing.*;
import javax.swing.border.*;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.basic.*;
import javax.swing.plaf.metal.MetalLookAndFeel;

/** Desktop visual system. No external dependencies. */
public final class DesktopAppearance {
    static final Color NAVY = new Color(16, 28, 46), SELECTED = new Color(35, 57, 78),
            CYAN = new Color(34, 211, 238), LIGHT = new Color(224, 233, 244),
            INK = new Color(15, 23, 42), MUTED = new Color(71, 85, 105),
            CANVAS = new Color(240, 244, 249), BORDER = new Color(213, 223, 234),
            WHITE = Color.WHITE, PRIMARY = new Color(13, 104, 131),
            SUCCESS = new Color(4, 120, 87), ERROR = new Color(185, 28, 28);
    private DesktopAppearance() {}

    static void install() {
        try { UIManager.setLookAndFeel(new MetalLookAndFeel()); }
        catch (UnsupportedLookAndFeelException ignored) {}
        var defaults = UIManager.getDefaults();
        for (Object key : java.util.Collections.list(defaults.keys())) {
            if (defaults.get(key) instanceof FontUIResource)
                UIManager.put(key, new FontUIResource("Segoe UI", Font.PLAIN, 13));
        }
        UIManager.put("Panel.background", CANVAS);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Button.background", WHITE);
        UIManager.put("Button.foreground", INK);
        UIManager.put("Button.margin", new Insets(7, 12, 7, 12));
        for (String type : new String[]{"TextField", "FormattedTextField", "TextArea", "ComboBox"}) {
            UIManager.put(type + ".background", WHITE);
            UIManager.put(type + ".foreground", INK);
            UIManager.put(type + ".selectionBackground", new Color(207, 250, 254));
            UIManager.put(type + ".selectionForeground", INK);
        }
        UIManager.put("TextField.border", BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(5, 7, 5, 7)));
        UIManager.put("CheckBox.background", CANVAS);
        UIManager.put("CheckBox.foreground", INK);
        UIManager.put("Table.background", WHITE);
        UIManager.put("Table.foreground", INK);
        UIManager.put("Table.gridColor", BORDER);
        UIManager.put("Table.rowHeight", 30);
        UIManager.put("Table.selectionBackground", new Color(207, 250, 254));
        UIManager.put("Table.selectionForeground", INK);
        UIManager.put("TableHeader.background", NAVY);
        UIManager.put("TableHeader.foreground", WHITE);
        UIManager.put("TableHeader.font", new FontUIResource("Segoe UI", Font.BOLD, 13));
        UIManager.put("ProgressBar.foreground", PRIMARY);
        UIManager.put("ProgressBar.background", new Color(226, 232, 240));
        UIManager.put("TabbedPane.background", CANVAS);
        UIManager.put("TabbedPane.foreground", INK);
        UIManager.put("ScrollPane.background", CANVAS);
        UIManager.put("Viewport.background", WHITE);
        UIManager.put("TitledBorder.border", BorderFactory.createLineBorder(BORDER));
        UIManager.put("TitledBorder.titleColor", MUTED);
        UIManager.put("TitledBorder.font", new FontUIResource("Segoe UI", Font.BOLD, 12));
        UIManager.put("MenuBar.background", WHITE);
        UIManager.put("Menu.background", WHITE);
        UIManager.put("Menu.foreground", INK);
    }

    static void configureNavigation(JTabbedPane tabs) {
        tabs.setTabPlacement(JTabbedPane.LEFT);
        tabs.setTabLayoutPolicy(JTabbedPane.WRAP_TAB_LAYOUT);
        tabs.setBackground(NAVY);
        tabs.setForeground(LIGHT);
        tabs.setFont(new Font("Segoe UI", Font.BOLD, 13));
        tabs.setUI(new NavigationUI());
        tabs.getAccessibleContext().setAccessibleName("CyberShield workspace navigation");
        // Deferred until the existing frame constructor mounts the content pane.
        SwingUtilities.invokeLater(() -> {
            if (SwingUtilities.getWindowAncestor(tabs) instanceof JFrame frame)
                DesktopGuide.install(frame, tabs);
        });
    }

    private static class NavigationUI extends BasicTabbedPaneUI {
        @Override protected Insets getTabAreaInsets(int placement) { return new Insets(89, 10, 10, 10); }
        @Override protected Insets getSelectedTabPadInsets(int placement) { return new Insets(0, 0, 0, 0); }
        @Override protected int calculateTabWidth(int placement, int index, FontMetrics fm) {
            return Math.max(210, super.calculateTabWidth(placement, index, fm) + 18);
        }
        @Override protected int calculateTabHeight(int placement, int index, int fontHeight) { return 48; }
        @Override protected void paintTabArea(Graphics graphics, int placement, int selectedIndex) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                int width = calculateTabAreaWidth(placement, runCount, maxTabWidth);
                int x = tabPane.getInsets().left, y = tabPane.getInsets().top;
                g.setColor(NAVY); g.fillRect(x, y, width, tabPane.getHeight());
                super.paintTabArea(g, placement, selectedIndex);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                g.setFont(new Font("Segoe UI", Font.BOLD, 23)); g.setColor(CYAN);
                g.drawString("CyberShield", x + 18, y + 34);
                g.setFont(new Font("Segoe UI", Font.PLAIN, 11)); g.setColor(LIGHT);
                g.drawString("PDC CONTROL CENTER", x + 19, y + 55);
                g.setColor(SELECTED); g.drawLine(x + 18, y + 69, x + width - 18, y + 69);
            } finally { g.dispose(); }
        }
        @Override protected void paintTabBackground(Graphics g, int p, int i, int x, int y, int w, int h, boolean selected) {
            g.setColor(selected ? SELECTED : NAVY); g.fillRoundRect(x + 2, y + 3, w - 4, h - 6, 12, 12);
            if (selected) { g.setColor(CYAN); g.fillRoundRect(x + 3, y + 10, 4, h - 20, 4, 4); }
        }
        @Override protected void paintTabBorder(Graphics g, int p, int i, int x, int y, int w, int h, boolean selected) {}
        @Override protected void paintText(Graphics g, int p, Font font, FontMetrics fm, int i, String title, Rectangle r, boolean selected) {
            g.setFont(font); g.setColor(selected ? CYAN : LIGHT);
            Rectangle b = rects[i];
            BasicGraphicsUtils.drawStringUnderlineCharAt(g, title, tabPane.getDisplayedMnemonicIndexAt(i),
                    b.x + 18, b.y + (b.height - fm.getHeight()) / 2 + fm.getAscent());
        }
        @Override protected void paintFocusIndicator(Graphics g, int p, Rectangle[] bounds, int i, Rectangle icon, Rectangle text, boolean selected) {
            if (selected && tabPane.hasFocus()) { Rectangle r = bounds[i]; g.setColor(CYAN); g.drawRoundRect(r.x+6,r.y+5,r.width-12,r.height-10,10,10); }
        }
    }

    private static final class SectionTabsUI extends BasicTabbedPaneUI {
        @Override protected Insets getTabInsets(int p,int i){return new Insets(7,12,8,12);}
        @Override protected Insets getSelectedTabPadInsets(int p){return new Insets(0,0,0,0);}
        @Override protected void paintTabBackground(Graphics g,int p,int i,int x,int y,int w,int h,boolean selected){
            g.setColor(selected?WHITE:CANVAS);g.fillRect(x,y,w,h);
            if(selected){g.setColor(PRIMARY);g.fillRect(x+2,y+h-3,w-4,3);}
        }
        @Override protected void paintTabBorder(Graphics g,int p,int i,int x,int y,int w,int h,boolean selected){}
        @Override protected void paintContentBorder(Graphics g,int p,int i){
            Insets in=tabPane.getInsets();int y=in.top+calculateTabAreaHeight(p,runCount,maxTabHeight);
            g.setColor(BORDER);g.drawRect(in.left,y,Math.max(0,tabPane.getWidth()-in.left-in.right-1),Math.max(0,tabPane.getHeight()-y-in.bottom-1));
        }
        @Override protected void paintFocusIndicator(Graphics g,int p,Rectangle[] b,int i,Rectangle icon,Rectangle text,boolean selected){
            if(selected&&tabPane.hasFocus()){Rectangle r=b[i];g.setColor(PRIMARY);g.drawRect(r.x+2,r.y+2,r.width-5,r.height-6);}
        }
    }

    static JPanel capabilityStrip() {
        JPanel panel = new JPanel(new GridLayout(1, 4, 8, 0));
        panel.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.setBorder(BorderFactory.createEmptyBorder(8, 0, 4, 0));
        panel.add(card("CPU PARALLELISM", Runtime.getRuntime().availableProcessors() + " logical CPUs", true));
        boolean cuda = false, backend = false, mpi = false;
        try { ProjectPaths p = ProjectPaths.discover();
            cuda = Files.isRegularFile(p.getCudaContainmentExecutable()) && Files.isRegularFile(p.getCudaDeviceInfoExecutable());
            backend = DesktopNetwork.findBackend(p.getProjectRoot()) != null;
        } catch (RuntimeException ignored) {}
        try { MpjEnvironment.discover(); mpi = true; } catch (RuntimeException ignored) {}
        panel.add(card("CUDA / GPU", cuda ? "Build found" : "Build required", cuda));
        panel.add(card("DISTRIBUTED TCP", backend ? "Backend found" : "Select backend", backend));
        panel.add(card("MPI RUNTIME", mpi ? "Libraries found" : "Setup required", mpi));
        panel.setToolTipText("Local dependency snapshot only; run a test to verify actual hardware or remote execution.");
        return panel;
    }

    static JPanel card(String title, String value, boolean available) {
        JPanel panel = new JPanel(new BorderLayout(0, 7)); panel.setBackground(WHITE);
        panel.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(12,12,12,12)));
        JLabel name = new JLabel(title); name.setForeground(MUTED); name.setFont(name.getFont().deriveFont(Font.BOLD, 10f));
        JLabel status = new JLabel(value); status.setFont(status.getFont().deriveFont(Font.BOLD, 14f)); status.setForeground(available ? SUCCESS : MUTED);
        panel.add(name, BorderLayout.NORTH); panel.add(status, BorderLayout.CENTER); return panel;
    }

    static void polishTables(Component c) {
        if(c instanceof JTabbedPane tabs && tabs.getTabPlacement()==JTabbedPane.TOP && !(tabs.getUI() instanceof SectionTabsUI)) { tabs.setUI(new SectionTabsUI()); tabs.setForeground(INK); }
        if (c instanceof JTable table) {
            table.setRowHeight(Math.max(30, table.getRowHeight()));
            table.setGridColor(BORDER); table.setShowVerticalLines(false);
            table.setIntercellSpacing(new Dimension(0, 1)); table.setFillsViewportHeight(true);
            if (table.getTableHeader() != null) {
                table.getTableHeader().setBackground(NAVY); table.getTableHeader().setForeground(WHITE);
                table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
                table.getTableHeader().setPreferredSize(new Dimension(table.getTableHeader().getPreferredSize().width, 32));
            }
        }
        if (c instanceof JButton b && !(b instanceof BasicArrowButton) && b.getText() != null && !b.getText().isBlank()) {
            if (!(b.getUI() instanceof FlatButtonUI)) b.setUI(new FlatButtonUI());
            b.setOpaque(false); b.setContentAreaFilled(false); b.setBorderPainted(false);
            b.setBorder(BorderFactory.createEmptyBorder(8, 13, 8, 13));
            String name = b.getText().toLowerCase(java.util.Locale.ROOT);
            boolean primary = name.startsWith("run") || name.startsWith("initialize") || name.startsWith("apply");
            b.putClientProperty("cybershield.primary", primary);
            b.setForeground(primary ? WHITE : INK);
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            b.setRolloverEnabled(true);
        }
        if (c instanceof Container container) for (Component child : container.getComponents()) polishTables(child);
    }

    private static final class FlatButtonUI extends BasicButtonUI {
        @Override public void paint(Graphics graphics, JComponent component) {
            AbstractButton button = (AbstractButton) component;
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                boolean primary = Boolean.TRUE.equals(button.getClientProperty("cybershield.primary"));
                Color fill = !button.isEnabled() ? new Color(229, 235, 242)
                        : primary ? (button.getModel().isRollover() ? PRIMARY.brighter() : PRIMARY)
                        : button.getModel().isRollover() ? new Color(225, 241, 247) : WHITE;
                if (button.isEnabled() && button.getModel().isPressed()) fill = fill.darker();
                g.setColor(fill); g.fillRoundRect(1, 1, button.getWidth()-2, button.getHeight()-2, 10, 10);
                g.setColor(primary && button.isEnabled() ? fill : BORDER);
                g.drawRoundRect(1, 1, button.getWidth()-3, button.getHeight()-3, 10, 10);
            } finally { g.dispose(); }
            super.paint(graphics, component);
        }
        @Override protected void paintFocus(Graphics g, AbstractButton b, Rectangle v, Rectangle t, Rectangle i) {
            g.setColor(CYAN); g.drawRoundRect(3, 3, b.getWidth()-7, b.getHeight()-7, 8, 8);
        }
    }
}
