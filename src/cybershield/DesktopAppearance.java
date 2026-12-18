package cybershield;

import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.util.Locale;
import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.event.ChangeListener;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.FontUIResource;
import javax.swing.plaf.UIResource;
import javax.swing.plaf.basic.*;
import javax.swing.plaf.metal.DefaultMetalTheme;
import javax.swing.plaf.metal.MetalLookAndFeel;
import javax.swing.table.DefaultTableCellRenderer;

/** Visual layer only: preserves existing Swing controls and execution contracts. */
public final class DesktopAppearance {
    static Color INK, MUTED, CANVAS, BORDER, SURFACE, PRIMARY, SUCCESS, ERROR, WARNING;
    private static Color sidebar, stripe, hover, disabled, selected, strong;
    static final Color SERIES_ONE = new Color(0x60606B);
    static final Color SERIES_TWO = new Color(0x707081);
    static final Color SERIES_THREE = new Color(0x52525A);
    static { palette(true); }

    private static boolean dark;
    private static final String[] DESCRIPTIONS = {
            "Interactive propagation and containment", "Native GPU execution and diagnostics",
            "Threading, scheduling and CPU benchmarks", "TCP workers and MPI cluster execution",
            "Compare execution modes and timing scopes", "Review verified runs and export reports"};
    private static boolean reducedMotion = Boolean.getBoolean("cybershield.reduceMotion")
            || DesktopPreferences.flag("reducedMotion");
    private DesktopAppearance() {}
    static boolean motionEnabled() { return !reducedMotion; }
    static boolean isDark() { return dark; }

    static void setReducedMotion(boolean reduced) {
        reducedMotion = reduced || Boolean.getBoolean("cybershield.reduceMotion");
        DesktopPreferences.putFlag("reducedMotion", reduced);
    }

    static void install() {
        install(DesktopPreferences.flag("dark"));
    }

    private static void palette(boolean darkTheme) {
        dark = darkTheme;
        CANVAS = shade(0xF5F4F1, 0x111113);
        sidebar = shade(0xECEBE8, 0x161618);
        SURFACE = shade(0xFFFFFF, 0x1A1A1D);
        BORDER = shade(0xDCDAD6, 0x2B2B30);
        strong = shade(0xAAA9A5, 0x414148);
        INK = shade(0x242426, 0xF4F4F5);
        MUTED = shade(0x646468, 0xA1A1AA);
        PRIMARY = shade(0x242426, 0xE4E4E7);
        SUCCESS = shade(0x32664B, 0x85B59D);
        ERROR = shade(0x993F48, 0xD68A90);
        WARNING = shade(0x825918, 0xC2A477);
        stripe = shade(0xFAF9F7, 0x222226);
        hover = shade(0xE7E6E3, 0x29292E);
        disabled = stripe;
        selected = shade(0xDEDDDA, 0x303035);
    }

    static void install(boolean darkTheme) {
        palette(darkTheme);
        MetalLookAndFeel.setCurrentTheme(new DesktopMetalTheme());
        try { UIManager.setLookAndFeel(new MetalLookAndFeel()); }
        catch (UnsupportedLookAndFeelException ignored) { }
        UIDefaults defaults = UIManager.getDefaults();
        for (Object key : java.util.Collections.list(defaults.keys())) {
            if (defaults.get(key) instanceof FontUIResource)
                UIManager.put(key, new FontUIResource("Segoe UI", Font.PLAIN, 13));
        }
        UIManager.put("Panel.background", CANVAS);
        UIManager.put("Label.foreground", INK);
        UIManager.put("Button.background", SURFACE);
        UIManager.put("Button.foreground", INK);
        UIManager.put("Button.disabledText", MUTED);
        UIManager.put("Button.margin", new Insets(8, 13, 8, 13));
        for (String type : new String[]{"TextField", "FormattedTextField", "TextArea", "ComboBox"}) {
            UIManager.put(type + ".background", SURFACE);
            UIManager.put(type + ".foreground", INK);
            UIManager.put(type + ".inactiveForeground", MUTED);
            UIManager.put(type + ".disabledForeground", MUTED);
            UIManager.put(type + ".selectionBackground", selected);
            UIManager.put(type + ".selectionForeground", INK);
        }
        UIManager.put("TextField.border", new InputBorder());
        UIManager.put("OptionPane.buttonFont", new FontUIResource("Segoe UI", Font.PLAIN, 13));
        UIManager.put("OptionPane.buttonPadding", 8);
        UIManager.put("OptionPane.minimumSize", new Dimension(360, 112));
        UIManager.put("FormattedTextField.border", new InputBorder());
        UIManager.put("ToolTip.background", SURFACE);
        UIManager.put("ToolTip.border", new javax.swing.plaf.BorderUIResource.CompoundBorderUIResource(
                BorderFactory.createLineBorder(BORDER), BorderFactory.createEmptyBorder(5, 8, 5, 8)));
        UIManager.put("ComboBoxUI", SelectorUI.class.getName());
        UIManager.put("ComboBox.disabledBackground", stripe);
        UIManager.put("ComboBox.selectionBackground", selected);
        UIManager.put("ComboBox.selectionForeground", INK);
        UIManager.put("Label.disabledForeground", MUTED);
        UIManager.put("ScrollBar.track", CANVAS);
        UIManager.put("ScrollBar.thumb", strong);
        UIManager.put("PopupMenu.background", SURFACE);
        UIManager.put("PopupMenu.border", new javax.swing.plaf.BorderUIResource.LineBorderUIResource(BORDER));
        UIManager.put("ToolTip.foreground", INK);
        UIManager.put("OptionPane.background", CANVAS);
        UIManager.put("OptionPane.messageForeground", INK);
        UIManager.put("List.background", SURFACE);
        UIManager.put("List.foreground", INK);
        UIManager.put("List.selectionBackground", selected);
        UIManager.put("List.selectionForeground", INK);
        UIManager.put("CheckBox.background", CANVAS);
        UIManager.put("CheckBox.foreground", INK);
        UIManager.put("CheckBox.icon", new CheckBoxIcon());
        UIManager.put("Table.background", SURFACE);
        UIManager.put("Table.foreground", INK);
        UIManager.put("Table.gridColor", BORDER);
        UIManager.put("Table.rowHeight", 32);
        UIManager.put("Table.selectionBackground", selected);
        UIManager.put("Table.selectionForeground", INK);
        UIManager.put("TableHeader.background", sidebar);
        UIManager.put("TableHeader.foreground", INK);
        UIManager.put("TableHeader.font", new FontUIResource("Segoe UI", Font.BOLD, 13));
        UIManager.put("ProgressBarUI", ChartUI.class.getName());
        UIManager.put("ProgressBar.foreground", SERIES_ONE);
        UIManager.put("ProgressBar.selectionForeground", Color.WHITE);
        UIManager.put("ProgressBar.selectionBackground", INK);
        UIManager.put("Separator.foreground", BORDER);
        UIManager.put("ScrollPane.border", new javax.swing.plaf.BorderUIResource.LineBorderUIResource(BORDER));
        UIManager.put("ProgressBar.background", disabled);
        UIManager.put("TabbedPane.background", CANVAS);
        UIManager.put("TabbedPane.foreground", INK);
        UIManager.put("ScrollPane.background", CANVAS);
        UIManager.put("Viewport.background", SURFACE);
        UIManager.put("ScrollBar.width", 12);
        UIManager.put("TitledBorder.border", BorderFactory.createLineBorder(BORDER));
        UIManager.put("TitledBorder.titleColor", MUTED);
        UIManager.put("TitledBorder.font", new FontUIResource("Segoe UI", Font.BOLD, 12));
        UIManager.put("MenuBar.background", SURFACE);
        for (String type : new String[]{"Menu", "MenuItem", "CheckBoxMenuItem"}) {
            UIManager.put(type + ".background", SURFACE);
            UIManager.put(type + ".foreground", INK);
            UIManager.put(type + ".selectionBackground", hover);
            UIManager.put(type + ".selectionForeground", INK);
            UIManager.put(type + ".acceleratorForeground", MUTED);
            UIManager.put(type + ".acceleratorSelectionForeground", INK);
        }
    }

    public static final class SelectorUI extends javax.swing.plaf.metal.MetalComboBoxUI {
        public static javax.swing.plaf.ComponentUI createUI(JComponent c) { return new SelectorUI(); }

        @Override public Dimension getMinimumSize(JComponent c) {
            Dimension size = new Dimension(super.getMinimumSize(c));
            // Metal leaves no allowance for the focus ring at fractional Windows scales.
            size.width += c.getFontMetrics(c.getFont()).charWidth('M');
            size.height = Math.max(size.height, 28);
            return size;
        }
    }

    // Table renderers may be detached while a theme changes. Read text colors at paint time.
    public static final class ChartUI extends BasicProgressBarUI {
        public static javax.swing.plaf.ComponentUI createUI(JComponent c) { return new ChartUI(); }
        @Override protected Color getSelectionBackground() { return INK; }
        @Override protected Color getSelectionForeground() { return Color.WHITE; }
    }

    private static Color shade(int light, int darkValue) {
        return new Color(dark ? darkValue : light);
    }

    private static final class DesktopMetalTheme extends DefaultMetalTheme {
        @Override public String getName() { return dark ? "Obsidian" : "Porcelain"; }
        @Override protected ColorUIResource getPrimary1() { return new ColorUIResource(BORDER); }
        @Override protected ColorUIResource getPrimary2() { return new ColorUIResource(selected); }
        @Override protected ColorUIResource getPrimary3() { return new ColorUIResource(hover); }
        @Override protected ColorUIResource getSecondary1() { return new ColorUIResource(MUTED); }
        @Override protected ColorUIResource getSecondary2() { return new ColorUIResource(BORDER); }
        @Override protected ColorUIResource getSecondary3() { return new ColorUIResource(SURFACE); }
        @Override protected ColorUIResource getBlack() { return new ColorUIResource(INK); }
        @Override protected ColorUIResource getWhite() { return new ColorUIResource(SURFACE); }
        @Override public ColorUIResource getFocusColor() { return new ColorUIResource(PRIMARY); }
        @Override public ColorUIResource getInactiveControlTextColor() { return new ColorUIResource(MUTED); }
        @Override public ColorUIResource getInactiveSystemTextColor() { return new ColorUIResource(MUTED); }
    }

    static void applyTheme(JFrame frame, JTabbedPane tabs, boolean obsidian) {
        if (dark == obsidian) return;
        Component focused = frame.getFocusOwner();
        var old = new Color[]{INK, MUTED, SUCCESS, ERROR, WARNING, SURFACE, PRIMARY, CANVAS, sidebar, BORDER, stripe, selected, hover, strong};
        install(obsidian);
        var current = new Color[]{INK, MUTED, SUCCESS, ERROR, WARNING, SURFACE, PRIMARY, CANVAS, sidebar, BORDER, stripe, selected, hover, strong};
        var colors = new java.util.IdentityHashMap<Color, Color>();
        for (int index = 0; index < old.length; index++) colors.put(old[index], current[index]);
        refreshWindow(frame, colors);
        if (tabs != null) {
            tabs.setUI(new NavigationUI());
            tabs.setBackground(sidebar);
            tabs.setForeground(MUTED);
            ((NavigationUI) tabs.getUI()).setCompact(DesktopPreferences.flag("compact"));
        }
        frame.validate();
        if (focused != null) focused.requestFocusInWindow();
    }

    private static void refreshWindow(Window window, java.util.Map<Color, Color> colors) {
        remap(window, colors);
        SwingUtilities.updateComponentTreeUI(window);
        polishTables(window);
        for (Window owned : window.getOwnedWindows()) {
            if (owned instanceof JDialog && owned.isDisplayable()) refreshWindow(owned, colors);
        }
    }

    private static javax.swing.border.Border remapBorder(javax.swing.border.Border border,
                                                        java.util.Map<Color, Color> colors) {
        if (border instanceof UIResource) return border;
        if (border instanceof javax.swing.border.LineBorder line && colors.containsKey(line.getLineColor()))
            return new javax.swing.border.LineBorder(colors.get(line.getLineColor()), line.getThickness(), line.getRoundedCorners());
        if (border instanceof javax.swing.border.CompoundBorder pair) {
            var outside = remapBorder(pair.getOutsideBorder(), colors);
            var inside = remapBorder(pair.getInsideBorder(), colors);
            if (outside != pair.getOutsideBorder() || inside != pair.getInsideBorder())
                return BorderFactory.createCompoundBorder(outside, inside);
        }
        return border;
    }

    private static void remap(Component component, java.util.Map<Color, Color> colors) {
        Color foreground = colors.get(component.getForeground());
        Color background = colors.get(component.getBackground());
        // Preserve explicit semantic colors when Swing reinstalls its defaults.
        if (foreground != null) component.setForeground(foreground);
        if (background != null) component.setBackground(background);
        if (component instanceof JComponent control)
            control.setBorder(remapBorder(control.getBorder(), colors));
        if (component instanceof JMenu menu) remap(menu.getPopupMenu(), colors);
        if (component instanceof JTable table) {
            table.setSelectionForeground(INK);
            table.setSelectionBackground(selected);
        }
        if (component instanceof JList<?> list) {
            list.setSelectionForeground(INK);
            list.setSelectionBackground(selected);
        }
        if (component instanceof javax.swing.text.JTextComponent text) {
            text.setSelectionColor(selected);
            text.setSelectedTextColor(INK);
            text.setCaretColor(INK);
            text.setDisabledTextColor(MUTED);
        }
        if (component instanceof Container parent) {
            for (Component child : parent.getComponents()) remap(child, colors);
        }
    }

    static void compact(JTabbedPane tabs, boolean compact) {
        if (tabs.getUI() instanceof NavigationUI navigation) navigation.setCompact(compact);
    }

    static void configureNavigation(JTabbedPane tabs) {
        tabs.setTabPlacement(JTabbedPane.LEFT);
        tabs.setTabLayoutPolicy(JTabbedPane.WRAP_TAB_LAYOUT);
        tabs.setBackground(sidebar);
        tabs.setForeground(MUTED);
        tabs.setFont(new Font("Segoe UI", Font.BOLD, 13));
        tabs.setUI(new NavigationUI());
        for (int index = 0; index < tabs.getTabCount(); index++) {
            tabs.setToolTipTextAt(index, tabs.getTitleAt(index) + " · Alt+" + (index + 1));
            tabs.setMnemonicAt(index, KeyEvent.VK_1 + index);
        }
        tabs.getAccessibleContext().setAccessibleName("CyberShield workspace navigation");
        // Keep component identities and workspace order intact for DesktopGuide and tests.
        for (int index : new int[]{1, 2, 4, 5}) {
            if (index < tabs.getTabCount() && tabs.getComponentAt(index) instanceof JPanel panel) {
                panel.setBorder(BorderFactory.createCompoundBorder(
                        new WorkspaceBorder(tabs.getTitleAt(index), DESCRIPTIONS[index]), panel.getBorder()));
            }
        }
        SwingUtilities.invokeLater(() -> {
            if (SwingUtilities.getWindowAncestor(tabs) instanceof JFrame frame) {
                DesktopGuide.install(frame, tabs);
                installViewMenu(frame, tabs);
            }
        });
    }

    private static void installViewMenu(JFrame frame, JTabbedPane tabs) {
        JMenuBar bar = frame.getJMenuBar();
        if (bar == null || Boolean.TRUE.equals(bar.getClientProperty("cybershield.view"))) return;
        bar.putClientProperty("cybershield.view", true);
        JMenu view = new JMenu("View");
        JMenuItem maximize = new JMenuItem("Maximize / restore");
        maximize.addActionListener(e -> {
            int state = frame.getExtendedState();
            frame.setExtendedState((state & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH
                    ? state & ~Frame.MAXIMIZED_BOTH : state | Frame.MAXIMIZED_BOTH);
        });
        JCheckBoxMenuItem compact = new JCheckBoxMenuItem("Compact sidebar", DesktopPreferences.flag("compact"));
        ((NavigationUI) tabs.getUI()).setCompact(compact.isSelected());
        compact.setAccelerator(KeyStroke.getKeyStroke(KeyEvent.VK_B, InputEvent.CTRL_DOWN_MASK));
        compact.addActionListener(e -> {
            ((NavigationUI) tabs.getUI()).setCompact(compact.isSelected());
            DesktopPreferences.putFlag("compact", compact.isSelected());
        });
        tabs.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke("ESCAPE"), "dismissNotice");
        tabs.getActionMap().put("dismissNotice", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent event) {
                ((NavigationUI) tabs.getUI()).clearStatus();
            }
        });
        view.add(compact);
        view.add(DesktopSettings.menuItem(frame, tabs));
        view.add(maximize);
        bar.add(view);
        DesktopFullscreen.install(frame, bar, view, maximize);
        bar.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 0, BORDER));
        bar.revalidate(); bar.repaint();
    }

    static void notifyStatus(Component source, String message, boolean error) {
        Window window = SwingUtilities.getWindowAncestor(source);
        if (window instanceof JFrame frame && frame.isShowing()
                && frame.getContentPane() instanceof JTabbedPane tabs && tabs.getUI() instanceof NavigationUI navigation) {
            navigation.notifyStatus(message, error);
        }
    }

    private static Graphics2D smooth(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        return g;
    }

    private static Color mix(Color a, Color b, double t) {
        t = Math.max(0, Math.min(1, t));
        return new Color((int)Math.round(a.getRed() + (b.getRed()-a.getRed())*t),
                (int)Math.round(a.getGreen() + (b.getGreen()-a.getGreen())*t),
                (int)Math.round(a.getBlue() + (b.getBlue()-a.getBlue())*t));
    }

    private static double ease(double t) { return 1 - Math.pow(1 - Math.max(0, Math.min(1, t)), 3); }

    private static final class NavigationUI extends BasicTabbedPaneUI {
        private Timer animator;
        private MouseAdapter pointer;
        private HierarchyListener visibilityListener;
        private Timer resizeTimer;
        private Timer statusTimer;
        private String notice = "";
        private boolean noticeError;
        private long noticeStarted;

        private void notifyStatus(String message, boolean error) {
            noticeStarted = System.nanoTime();
            notice = message;
            noticeError = error;
            tabPane.getAccessibleContext().setAccessibleDescription(message);
            statusTimer.setInitialDelay(motionEnabled() ? 16 : 7000);
            statusTimer.restart();
            tabPane.repaint();
        }

        private void clearStatus() {
            statusTimer.stop();
            notice = "";
            tabPane.getAccessibleContext().setAccessibleDescription(null);
            tabPane.repaint();
        }
        private int sidebarWidth = 218;
        private int widthFrom = 218;
        private int widthTarget = 218;
        private long widthStarted;

        private void setCompact(boolean compact) {
            widthFrom = sidebarWidth;
            widthTarget = compact ? 49 : 218;
            widthStarted = System.nanoTime();
            if (motionEnabled() && tabPane.isShowing() && widthFrom != widthTarget) {
                resizeTimer.restart();
            } else {
                setSidebarWidth(widthTarget);
            }
        }

        private void setSidebarWidth(int width) {
            if (sidebarWidth == width) return;
            sidebarWidth = width;
            tabPane.revalidate();
            tabPane.repaint();
        }
        private int hover = -1, targetY = Integer.MIN_VALUE;
        private double fromY, currentY;
        private long started;

        @Override protected void installListeners() {
            super.installListeners();
            animator = new Timer(16, e -> {
                if (tabPane == null || !tabPane.isShowing() || reducedMotion) { animator.stop(); if (tabPane != null) tabPane.repaint(); return; }
                if (System.nanoTime() - started >= 160_000_000L) animator.stop();
                tabPane.repaint();
            });
            animator.setCoalesce(true);
            resizeTimer = new Timer(16, event -> {
                double elapsed = (System.nanoTime() - widthStarted) / 220_000_000.0;
                if (!motionEnabled() || elapsed >= 1) {
                    resizeTimer.stop();
                    setSidebarWidth(widthTarget);
                } else {
                    setSidebarWidth((int) Math.round(widthFrom + (widthTarget - widthFrom) * ease(elapsed)));
                }
            });
            statusTimer = new Timer(7000, event -> {
                long elapsed = (System.nanoTime() - noticeStarted) / 1_000_000;
                if (elapsed >= 7000) {
                    clearStatus();
                    return;
                }
                tabPane.repaint(0, tabPane.getHeight() - 26, tabPane.getWidth(), 26);
                long delay = !motionEnabled() ? 7000 - elapsed
                        : elapsed < 180 || elapsed >= 6820 ? 16 : 6820 - elapsed;
                statusTimer.setInitialDelay((int) delay);
                statusTimer.restart();
            });
            statusTimer.setRepeats(false);
            visibilityListener = event -> {
                if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !tabPane.isShowing()) {
                    animator.stop();
                    resizeTimer.stop();
                    setSidebarWidth(widthTarget);
                    clearStatus();
                }
            };
            tabPane.addHierarchyListener(visibilityListener);
            pointer = new MouseAdapter() {
                @Override public void mouseMoved(MouseEvent e) {
                    int next = tabForCoordinate(tabPane, e.getX(), e.getY());
                    if (next != hover) { hover = next; tabPane.repaint(); }
                }
                @Override public void mouseExited(MouseEvent e) { hover = -1; tabPane.repaint(); }
            };
            tabPane.addMouseListener(pointer); tabPane.addMouseMotionListener(pointer);
        }
        @Override protected void uninstallListeners() {
            animator.stop();
            resizeTimer.stop();
            clearStatus();
            tabPane.removeHierarchyListener(visibilityListener);
            if (pointer != null) { tabPane.removeMouseListener(pointer); tabPane.removeMouseMotionListener(pointer); }
            super.uninstallListeners();
        }
        @Override protected Insets getTabAreaInsets(int placement) { return new Insets(108, 12, 12, 12); }
        @Override protected Insets getSelectedTabPadInsets(int placement) { return new Insets(0, 0, 0, 0); }
        @Override protected Insets getContentBorderInsets(int placement) { return new Insets(0, 0, 26, 0); }
        @Override protected void paintContentBorder(Graphics graphics, int placement, int selectedIndex) {
            if (selectedIndex < 0) return;
            Graphics2D g = smooth(graphics);
            try {
                int x = calculateTabAreaWidth(placement, runCount, maxTabWidth);
                int y = tabPane.getHeight() - 26;
                g.setColor(SURFACE);
                g.fillRect(x, y, tabPane.getWidth() - x, 26);
                g.setColor(BORDER);
                g.drawLine(x, y, tabPane.getWidth(), y);
                g.setColor(MUTED);
                g.setFont(tabPane.getFont().deriveFont(Font.PLAIN, 12f));
                String workspace = tabPane.getTitleAt(selectedIndex);
                g.drawString(workspace, x + 12, y + 17);
                if (!notice.isEmpty()) {
                    int from = x + 24 + g.getFontMetrics().stringWidth(workspace);
                    int right = tabPane.getWidth() - 12;
                    g.clipRect(from, y, Math.max(0, right - from), 26);
                    if (motionEnabled()) {
                        double age = (System.nanoTime() - noticeStarted) / 1_000_000.0;
                        g.setComposite(AlphaComposite.SrcOver.derive((float) ease(Math.min(age, 7000 - age) / 180)));
                    }
                    g.setColor(noticeError ? ERROR : SUCCESS);
                    g.drawString(notice, Math.max(from, right - g.getFontMetrics().stringWidth(notice)), y + 17);
                }
            } finally {
                g.dispose();
            }
        }
        private int effectiveWidth() {
            return tabPane.getWidth() > 0 && tabPane.getWidth() < 1140 ? 49 : sidebarWidth;
        }

        @Override protected int calculateTabWidth(int p, int i, FontMetrics fm) {
            return effectiveWidth();
        }
        @Override protected int calculateTabHeight(int p, int i, int fontHeight) { return 53; }

        private double selectedY(int next) {
            long now = System.nanoTime();
            if (targetY == Integer.MIN_VALUE || reducedMotion || !tabPane.isShowing()) {
                targetY = next; currentY = fromY = next; if (animator != null) animator.stop(); return next;
            }
            double elapsed = (now - started) / 160_000_000.0;
            currentY = fromY + (targetY - fromY)*ease(elapsed);
            if (next != targetY) { fromY = currentY; targetY = next; started = now; animator.start(); }
            else if (elapsed >= 1) animator.stop();
            return currentY;
        }

        @Override protected void paintTabArea(Graphics graphics, int p, int selectedIndex) {
            Graphics2D g = smooth(graphics);
            try {
                int w = calculateTabAreaWidth(p, runCount, maxTabWidth);
                int x = tabPane.getInsets().left, y = tabPane.getInsets().top;
                g.clipRect(x, y, w, tabPane.getHeight()-y);
                g.setColor(sidebar);
                g.fillRect(x, y, w, tabPane.getHeight());
                // Brand mark and product title.
                g.setColor(DesktopAppearance.selected); g.fillRoundRect(x+16, y+19, 37, 37, 12, 12);
                drawShield(g, x+25, y+26, 19, INK);
                g.setFont(new Font("Segoe UI", Font.BOLD, 19)); g.setColor(INK);
                if (effectiveWidth() >= 150) g.drawString("CyberShield", x+62, y+36);
                g.setFont(new Font("Segoe UI", Font.PLAIN, 10)); g.setColor(MUTED);
                if (effectiveWidth() >= 160) g.drawString("Containment simulator", x+63, y+51);
                g.setColor(BORDER); g.drawLine(x+16, y+72, x+w-16, y+72);
                g.setFont(new Font("Segoe UI", Font.BOLD, 10)); g.setColor(MUTED);
                if (effectiveWidth() >= 110) g.drawString("WORKSPACES", x+19, y+94);
                if (selectedIndex >= 0 && selectedIndex < rects.length) {
                    Rectangle b = rects[selectedIndex];
                    int animated = (int)Math.round(selectedY(b.y));
                    g.setColor(DesktopAppearance.selected); g.fillRoundRect(b.x+1, animated+4, b.width-2, b.height-8, 10, 10);
                    g.setColor(INK); g.fillRoundRect(b.x+1, animated+12, 4, b.height-24, 4, 4);
                }
                super.paintTabArea(g, p, selectedIndex);
                int footer = tabPane.getHeight()-62;
                int bottom = rects.length == 0 ? 0 : rects[Math.max(0,tabPane.getTabCount()-1)].y + rects[Math.max(0,tabPane.getTabCount()-1)].height;
                if (effectiveWidth() >= 190 && footer > bottom+18) {
                    g.setColor(BORDER); g.drawLine(x+16, footer, x+w-16, footer);
                    g.setFont(new Font("Segoe UI", Font.BOLD, 11)); g.setColor(MUTED);
                    g.drawString("F1  ·  Test guide", x+19, footer+21);
                    g.setFont(new Font("Segoe UI", Font.PLAIN, 10)); g.setColor(MUTED);
                    g.drawString("Ctrl+Shift+N  ·  Network setup", x+19, footer+40);
                }
            } finally { g.dispose(); }
        }
        @Override protected void paintTabBackground(Graphics graphics, int p, int i, int x, int y, int w, int h, boolean selected) {
            if (!selected && hover == i) {
                graphics.setColor(DesktopAppearance.hover); graphics.fillRoundRect(x+1,y+4,w-2,h-8,10,10);
            }
        }
        @Override protected void paintTabBorder(Graphics g, int p, int i, int x, int y, int w, int h, boolean selected) { }
        @Override protected void paintText(Graphics graphics, int p, Font font, FontMetrics fm, int i, String title, Rectangle r, boolean selected) {
            Graphics2D g = smooth(graphics);
            try {
                Rectangle b = rects[i]; Color color = selected ? INK : MUTED;
                g.clip(b);
                int iconX = effectiveWidth() < 80 ? b.x + (b.width - 18) / 2 : b.x + 14;
                drawNavIcon(g, i, iconX, b.y + (b.height - 18) / 2, color);
                if (effectiveWidth() < 80) return;
                g.setFont(font); g.setColor(color);
                BasicGraphicsUtils.drawStringUnderlineCharAt(g, title, tabPane.getDisplayedMnemonicIndexAt(i),
                        b.x+43, b.y+(b.height-fm.getHeight())/2+fm.getAscent());
            } finally { g.dispose(); }
        }
        @Override protected void paintFocusIndicator(Graphics g, int p, Rectangle[] bounds, int i, Rectangle icon, Rectangle text, boolean selected) {
            if (selected && tabPane.hasFocus()) { Rectangle r=bounds[i]; g.setColor(INK); g.drawRoundRect(r.x+7,r.y+7,r.width-15,r.height-15,12,12); }
        }
    }

    static void drawShield(Graphics2D g, int x, int y, int size, Color color) {
        Graphics2D p=(Graphics2D)g.create();
        try {
            p.translate(x,y); p.scale(size/18.0,size/18.0); p.setColor(color);
            p.setStroke(new BasicStroke(1.7f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            Path2D s=new Path2D.Double(); s.moveTo(9,1); s.lineTo(16,4); s.lineTo(15,11); s.quadTo(13,15,9,17); s.quadTo(5,15,3,11); s.lineTo(2,4); s.closePath(); p.draw(s);
            p.drawLine(6,9,8,11); p.drawLine(8,11,12,7);
        } finally {p.dispose();}
    }
    private static void drawNavIcon(Graphics2D g,int index,int x,int y,Color color) {
        Graphics2D p=(Graphics2D)g.create();
        try {
            p.translate(x,y); p.setColor(color); p.setStroke(new BasicStroke(1.6f,BasicStroke.CAP_ROUND,BasicStroke.JOIN_ROUND));
            switch(index) {
                case 0 -> { p.drawLine(4,4,14,4); p.drawLine(4,4,9,14); p.drawLine(14,4,9,14); for(int[] v:new int[][]{{4,4},{14,4},{9,14}}){p.setColor(sidebar);p.fillOval(v[0]-2,v[1]-2,5,5);p.setColor(color);p.drawOval(v[0]-2,v[1]-2,5,5);} }
                case 1 -> {p.drawRoundRect(1,3,16,11,3,3);p.drawOval(5,5,7,7);p.drawLine(5,16,13,16);}
                case 2 -> {p.drawRoundRect(4,4,10,10,2,2);p.drawRect(7,7,4,4);for(int k:new int[]{6,9,12}){p.drawLine(k,1,k,4);p.drawLine(k,14,k,17);p.drawLine(1,k,4,k);p.drawLine(14,k,17,k);}}
                case 3 -> {p.drawRoundRect(6,1,6,5,2,2);p.drawRoundRect(1,12,6,5,2,2);p.drawRoundRect(11,12,6,5,2,2);p.drawLine(9,6,9,9);p.drawLine(4,9,14,9);p.drawLine(4,9,4,12);p.drawLine(14,9,14,12);}
                case 4 -> {p.drawLine(2,2,2,16);p.drawLine(2,16,17,16);p.drawRoundRect(5,10,2,4,1,1);p.drawRoundRect(9,6,2,8,1,1);p.drawRoundRect(13,2,2,12,1,1);}
                default -> {p.drawRoundRect(3,1,12,16,2,2);p.drawLine(6,6,12,6);p.drawLine(6,9,12,9);p.drawLine(6,12,10,12);}
            }
        } finally {p.dispose();}
    }

    private static final class WorkspaceBorder extends AbstractBorder {
        private final String title, description;
        WorkspaceBorder(String title,String description){this.title=title;this.description=description;}
        @Override public Insets getBorderInsets(Component c,Insets i){i.set(66,16,14,16);return i;}
        @Override public void paintBorder(Component c,Graphics graphics,int x,int y,int w,int h){
            Graphics2D g=smooth(graphics);try{
                g.setColor(CANVAS);g.fillRect(x,y,w,64);
                g.setColor(INK);g.setFont(new Font("Segoe UI",Font.BOLD,24));g.drawString(title,x+17,y+29);
                g.setColor(MUTED);g.setFont(new Font("Segoe UI",Font.PLAIN,12));g.drawString(description,x+18,y+48);
                g.setColor(BORDER);g.drawLine(x+16,y+59,x+w-16,y+59);
            }finally{g.dispose();}
        }
    }

    private static final class CheckBoxIcon implements Icon, UIResource {
        @Override public int getIconWidth() { return 16; }
        @Override public int getIconHeight() { return 16; }

        @Override public void paintIcon(Component component, Graphics graphics, int x, int y) {
            AbstractButton box = (AbstractButton) component;
            boolean checked = box.isSelected();
            Graphics2D g = smooth(graphics);
            try {
                g.setColor(!box.isEnabled() ? disabled : checked ? PRIMARY : SURFACE);
                g.fillRoundRect(x + 1, y + 1, 14, 14, 5, 5);
                g.setColor(box.isEnabled() && checked ? PRIMARY : MUTED);
                g.drawRoundRect(x + 1, y + 1, 14, 14, 5, 5);
                if (checked) {
                    g.setColor(!box.isEnabled() ? MUTED : CANVAS);
                    g.setStroke(new BasicStroke(1.8f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.drawPolyline(new int[] {x + 4, x + 7, x + 12}, new int[] {y + 8, y + 11, y + 5}, 3);
                }
            } finally {
                g.dispose();
            }
        }
    }

    private static final class InputBorder extends AbstractBorder implements UIResource {
        @Override public Insets getBorderInsets(Component c,Insets i){i.set(6,9,6,9);return i;}
        @Override public void paintBorder(Component c,Graphics graphics,int x,int y,int w,int h){
            Graphics2D g=smooth(graphics);try{g.setColor(c.hasFocus()?PRIMARY:strong);g.setStroke(new BasicStroke(c.hasFocus()?1.6f:1f));g.drawRoundRect(x+1,y+1,Math.max(0,w-3),Math.max(0,h-3),9,9);}finally{g.dispose();}
        }
    }

    private static final class SectionTabsUI extends BasicTabbedPaneUI {
        @Override protected Insets getTabInsets(int p,int i){return new Insets(8,12,9,12);}
        @Override protected Insets getSelectedTabPadInsets(int p){return new Insets(0,0,0,0);}
        @Override protected void paintTabBackground(Graphics graphics,int p,int i,int x,int y,int w,int h,boolean selected){
            Graphics2D g=smooth(graphics);try{g.setColor(selected ? SURFACE : CANVAS);g.fillRoundRect(x+1,y+1,w-2,h-1,10,10);if(selected){g.setColor(PRIMARY);g.fillRoundRect(x+8,y+h-4,w-16,3,3,3);}}finally{g.dispose();}
        }
        @Override protected void paintTabBorder(Graphics g,int p,int i,int x,int y,int w,int h,boolean selected){}
        @Override protected void paintContentBorder(Graphics g,int p,int i){
            // Respect all tab placements, including nested charts with bottom/side tabs.
            if(p!=JTabbedPane.TOP){super.paintContentBorder(g,p,i);return;}
            Insets in=tabPane.getInsets();int y=in.top+calculateTabAreaHeight(p,runCount,maxTabHeight);
            g.setColor(BORDER);g.drawRect(in.left,y,Math.max(0,tabPane.getWidth()-in.left-in.right-1),Math.max(0,tabPane.getHeight()-y-in.bottom-1));
        }
        @Override protected void paintFocusIndicator(Graphics g,int p,Rectangle[] b,int i,Rectangle icon,Rectangle text,boolean selected){if(selected&&tabPane.hasFocus()){Rectangle r=b[i];g.setColor(PRIMARY);g.drawRoundRect(r.x+2,r.y+2,r.width-5,r.height-6,8,8);}}
    }

    static JPanel card(String title,String value,boolean available){
        JPanel panel=new JPanel(new BorderLayout(0,8)){
            @Override protected void paintComponent(Graphics graphics){Graphics2D g=smooth(graphics);try{g.setColor(CANVAS);g.fillRoundRect(1,3,getWidth()-2,getHeight()-3,10,10);g.setColor(SURFACE);g.fillRoundRect(1,0,getWidth()-3,getHeight()-4,10,10);g.setColor(BORDER);g.drawRoundRect(1,0,getWidth()-3,getHeight()-5,10,10);}finally{g.dispose();}}
        }; panel.setOpaque(false);panel.setBorder(BorderFactory.createEmptyBorder(14,14,17,14));
        JLabel name=new JLabel(title);name.setForeground(MUTED);name.setFont(name.getFont().deriveFont(Font.BOLD,10f));
        JLabel status=new JLabel(value,new DotIcon(available),SwingConstants.LEADING);status.setFont(status.getFont().deriveFont(Font.BOLD,14f));status.setForeground(available?SUCCESS:MUTED);status.setIconTextGap(7);
        panel.add(name,BorderLayout.NORTH);panel.add(status,BorderLayout.CENTER);return panel;
    }
    private record DotIcon(boolean available) implements Icon {
        public int getIconWidth(){return 10;}public int getIconHeight(){return 10;}
        public void paintIcon(Component c,Graphics graphics,int x,int y){Graphics2D g=smooth(graphics);try{Color color=available?SUCCESS:MUTED;g.setColor(mix(color,SURFACE,.78));g.fillOval(x,y,10,10);g.setColor(color);g.fillOval(x+2,y+2,6,6);}finally{g.dispose();}}
    }

    private record ColumnHeading(javax.swing.table.TableCellRenderer delegate)
            implements javax.swing.table.TableCellRenderer, UIResource {
        @Override public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                                  boolean focus, int row, int column) {
            var component = delegate.getTableCellRendererComponent(table, value, selected, focus, row, column);
            if (component instanceof JLabel label && column >= 0 && column < table.getColumnCount()) {
                Class<?> type = table.getColumnClass(column);
                boolean custom = table.getColumnModel().getColumn(column).getCellRenderer() != null;
                int alignment = custom || type == Boolean.class ? SwingConstants.CENTER
                        : Number.class.isAssignableFrom(type) ? SwingConstants.RIGHT : SwingConstants.LEFT;
                label.setHorizontalAlignment(alignment);
                int available = table.getColumnModel().getColumn(column).getWidth();
                int text = label.getFontMetrics(label.getFont()).stringWidth(java.util.Objects.toString(label.getText(), ""));
                if (label.getIcon() != null) text += label.getIcon().getIconWidth() + label.getIconTextGap();
                int padding = Math.clamp((available - text - 2) / 2, 0, 8);
                label.setBorder(BorderFactory.createCompoundBorder(
                        BorderFactory.createMatteBorder(0, 0, 1, 0, focus ? PRIMARY : BORDER),
                        BorderFactory.createEmptyBorder(0, padding, 0, padding)));
            }
            return component;
        }
    }

    static void polishTables(Component c) {
        if(c instanceof JTabbedPane tabs && tabs.getTabPlacement()==JTabbedPane.TOP && !(tabs.getUI() instanceof SectionTabsUI)){tabs.setUI(new SectionTabsUI());tabs.setForeground(INK);}
        if(c instanceof JTable table){
            table.setRowHeight(Math.max(32,table.getRowHeight()));table.setGridColor(BORDER);table.setShowVerticalLines(false);table.setIntercellSpacing(new Dimension(0,1));table.setFillsViewportHeight(true);
            if(table.getDefaultRenderer(Object.class) instanceof UIResource && !(table.getDefaultRenderer(Object.class) instanceof StripeRenderer))table.setDefaultRenderer(Object.class,new StripeRenderer(false));
            if(table.getDefaultRenderer(Number.class) instanceof UIResource && !(table.getDefaultRenderer(Number.class) instanceof StripeRenderer))table.setDefaultRenderer(Number.class,new StripeRenderer(true));
            var header = table.getTableHeader();
            if (header != null) {
                header.setBackground(sidebar);
                header.setForeground(INK);
                header.setFont(new Font("Segoe UI", Font.BOLD, 13));
                var renderer = header.getDefaultRenderer();
                if (renderer instanceof UIResource && !(renderer instanceof ColumnHeading))
                    header.setDefaultRenderer(new ColumnHeading(renderer));
                header.setPreferredSize(new Dimension(header.getPreferredSize().width, 34));
            }
        }
        if(c instanceof JButton b && !(b instanceof BasicArrowButton) && b.getText()!=null && !b.getText().isBlank()){
            if(!(b.getUI() instanceof AnimatedButtonUI))b.setUI(new AnimatedButtonUI());
            b.setOpaque(false);b.setContentAreaFilled(false);b.setBorderPainted(false);b.setBorder(BorderFactory.createEmptyBorder(9,14,9,14));
            String name=b.getText().toLowerCase(Locale.ROOT);
            boolean primary=name.startsWith("run")||name.startsWith("initialize")||name.startsWith("apply");
            boolean destructive = name.startsWith("delete ") || name.startsWith("remove ");
            b.putClientProperty("cybershield.primary", primary);
            b.putClientProperty("cybershield.destructive", destructive);
            b.setForeground(primary ? (CANVAS) : destructive ? ERROR : INK);
            b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
            b.setRolloverEnabled(true);
        }
        if (c instanceof JComboBox<?> combo && (combo.getBorder() == null || combo.getBorder() instanceof UIResource))
            combo.setBorder(new javax.swing.plaf.BorderUIResource.LineBorderUIResource(strong));
        if(c instanceof JScrollBar scroll && !(scroll.getUI() instanceof SlimScrollUI)) scroll.setUI(new SlimScrollUI());
        if(c instanceof Container container){
            for(Component child:container.getComponents())polishTables(child);
            // Apply the same visual system to controls added after a run, without changing their actions.
            if((container instanceof JPanel || container instanceof JTabbedPane || container instanceof JScrollPane) && container instanceof JComponent j && !Boolean.TRUE.equals(j.getClientProperty("cybershield.dynamicStyle"))){
                j.putClientProperty("cybershield.dynamicStyle",true);
                container.addContainerListener(new ContainerAdapter(){@Override public void componentAdded(ContainerEvent e){Component child=e.getChild();SwingUtilities.invokeLater(()->{if(child.getParent()==container)polishTables(child);});}});
            }
        }
    }

    private static final class StripeRenderer extends DefaultTableCellRenderer.UIResource {
        private final boolean numeric;
        StripeRenderer(boolean numeric){this.numeric=numeric;}
        @Override public Component getTableCellRendererComponent(JTable table,Object value,boolean selected,boolean focus,int row,int column){
            super.getTableCellRendererComponent(table,value,selected,focus,row,column);setHorizontalAlignment(numeric?RIGHT:LEFT);
            if(!selected){setBackground(row%2==0?SURFACE:stripe);String s=String.valueOf(value);setForeground(s.equals("COMPROMISED")||s.equals("FAIL")?DesktopAppearance.ERROR:s.equals("HEALTHY")||s.equals("PASS")?SUCCESS:INK);}
            if(!focus)setBorder(BorderFactory.createEmptyBorder(0,10,0,10));return this;
        }
    }

    private static final class SlimScrollUI extends BasicScrollBarUI {
        @Override protected void configureScrollBarColors(){thumbColor=strong;trackColor=CANVAS;}
        @Override protected JButton createDecreaseButton(int orientation){return hiddenArrow();}
        @Override protected JButton createIncreaseButton(int orientation){return hiddenArrow();}
        private JButton hiddenArrow(){JButton b=new JButton();Dimension d=new Dimension(0,0);b.setPreferredSize(d);b.setMinimumSize(d);b.setMaximumSize(d);return b;}
        @Override protected Dimension getMinimumThumbSize(){return new Dimension(8,24);}
        @Override protected void paintTrack(Graphics g,JComponent c,Rectangle r){g.setColor(CANVAS);g.fillRect(r.x,r.y,r.width,r.height);}
        @Override protected void paintThumb(Graphics graphics,JComponent c,Rectangle r){if(!c.isEnabled()||r.isEmpty())return;Graphics2D g=smooth(graphics);try{g.setColor(isDragging?PRIMARY:isThumbRollover()?MUTED:thumbColor);g.fillRoundRect(r.x+2,r.y+2,Math.max(1,r.width-4),Math.max(1,r.height-4),9,9);}finally{g.dispose();}}
    }

    private static final class AnimatedButtonUI extends BasicButtonUI {
        @Override protected void paintText(Graphics g, AbstractButton button, Rectangle bounds, String text) {
            if (button.isEnabled()) {
                super.paintText(g, button, bounds, text);
                return;
            }
            g.setColor(MUTED);
            BasicGraphicsUtils.drawStringUnderlineCharAt(g, text, button.getDisplayedMnemonicIndex(),
                    bounds.x, bounds.y + g.getFontMetrics().getAscent());
        }

        private Timer timer;
        private ChangeListener listener;
        private HierarchyListener visibility;
        private double start;
        private double target;
        private long started;

        @Override protected void installListeners(AbstractButton button) {
            super.installListeners(button);
            timer = new Timer(16, event -> {
                if (!button.isShowing() || reducedMotion || System.nanoTime() - started >= 120_000_000L) timer.stop();
                button.repaint();
            });
            timer.setCoalesce(true);
            listener = event -> {
                ButtonModel model = button.getModel();
                double next = button.isEnabled() ? model.isPressed() && model.isArmed() ? 2 : model.isRollover() ? 1 : 0 : 0;
                if (next != target) {
                    start = sample();
                    target = next;
                    started = System.nanoTime();
                    if (!reducedMotion && button.isShowing()) timer.restart();
                    else timer.stop();
                    button.repaint();
                }
            };
            visibility = event -> {
                if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && !button.isShowing()) timer.stop();
            };
            button.addChangeListener(listener);
            button.addHierarchyListener(visibility);
        }

        @Override protected void uninstallListeners(AbstractButton button) {
            timer.stop();
            button.removeChangeListener(listener);
            button.removeHierarchyListener(visibility);
            super.uninstallListeners(button);
        }

        private double sample() {
            if (reducedMotion || !timer.isRunning()) return target;
            double elapsed = (System.nanoTime() - started) / 120_000_000.0;
            if (elapsed >= 1) timer.stop();
            return start + (target - start) * ease(elapsed);
        }

        @Override public void paint(Graphics graphics, JComponent component) {
            AbstractButton button = (AbstractButton) component;
            boolean primary = Boolean.TRUE.equals(button.getClientProperty("cybershield.primary"));
            boolean destructive = Boolean.TRUE.equals(button.getClientProperty("cybershield.destructive"));
            Color base = primary ? PRIMARY : SURFACE;
            Color highlight = primary ? shade(0x39393E, 0xF4F4F5) : destructive ? mix(SURFACE, ERROR, .08) : hover;
            Color pressed = primary ? shade(0x48484F, 0xCFCFD4) : destructive ? mix(SURFACE, ERROR, .14) : selected;
            double phase = sample();
            Color fill = !button.isEnabled() ? disabled
                    : phase <= 1 ? mix(base, highlight, phase) : mix(highlight, pressed, phase - 1);
            Color outline = BORDER;
            if (button.isEnabled()) {
                if (primary) outline = mix(fill, sidebar, .12);
                if (destructive) outline = mix(BORDER, ERROR, .32);
            }
            Graphics2D g = smooth(graphics);
            try {
                int width = button.getWidth();
                int height = button.getHeight();
                g.setColor(fill);
                g.fillRoundRect(1, 1, width - 2, height - 2, 12, 12);
                g.setColor(outline);
                g.drawRoundRect(1, 1, width - 3, height - 3, 12, 12);
            } finally {
                g.dispose();
            }
            super.paint(graphics, component);
        }

        @Override protected void paintFocus(Graphics g, AbstractButton button, Rectangle view, Rectangle text, Rectangle icon) {
            boolean primary = Boolean.TRUE.equals(button.getClientProperty("cybershield.primary"));
            g.setColor(primary ? (CANVAS) : PRIMARY);
            g.drawRoundRect(4, 4, button.getWidth() - 9, button.getHeight() - 9, 9, 9);
        }
    }
}
