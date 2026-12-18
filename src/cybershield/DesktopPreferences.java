package cybershield;

import java.awt.Dimension;
import java.awt.Frame;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.nio.file.Path;
import java.util.prefs.Preferences;
import javax.swing.JFrame;

final class DesktopPreferences {
    static final Preferences PREFERENCES = Distribution.preferences();

    private DesktopPreferences() {}

    static boolean flag(String key) {
        return PREFERENCES.getBoolean(key, key.equals("dark"));
    }

    static void putFlag(String key, boolean value) {
        PREFERENCES.putBoolean(key, value);
    }

    static Path backendDirectory() {
        return backendDirectory(PREFERENCES);
    }

    static Path backendDirectory(Preferences preferences) {
        try {
            return readBackendDirectory(preferences.get("backendDirectory", ""));
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static void setBackendDirectory(String value) {
        setBackendDirectory(PREFERENCES, value);
    }

    static void setBackendDirectory(Preferences preferences, String value) {
        Path directory = readBackendDirectory(value);
        if (directory == null) {
            preferences.remove("backendDirectory");
        } else {
            preferences.put("backendDirectory", directory.toString());
        }
    }

    private static Path readBackendDirectory(String value) {
        if (value.isBlank()) return null;
        Path directory = Path.of(value.strip());
        if (!directory.isAbsolute() || !DesktopNetwork.isBackend(directory.normalize())) {
            throw new IllegalArgumentException("Choose an absolute directory containing the compiled TCP worker and coordinator.");
        }
        return directory.normalize();
    }

    static int timeout(String key, int fallback) {
        int value = PREFERENCES.getInt(key, fallback);
        return value >= 1 && value <= 3_600_000 ? value : fallback;
    }

    static String project() {
        String value=PREFERENCES.get("developerProject","");
        try {return !value.isBlank() && Path.of(value).isAbsolute() ? value : "";}
        catch (IllegalArgumentException invalid) {return "";}
    }

    static void project(String value) {PREFERENCES.put("developerProject",value);}

    static String mpjHome() {
        return PREFERENCES.get("mpjHome", "");
    }

    static void saveExecution(String backend, String mpj, int connect, int read) {
        if (!Distribution.BUNDLED) {
            if (!mpj.isBlank()) MpjEnvironment.at(mpj);
            setBackendDirectory(backend);
            PREFERENCES.put("mpjHome", mpj.strip());
        }
        PREFERENCES.putInt("connect", connect);
        PREFERENCES.putInt("read", read);
    }

    static void restoreWindow(JFrame frame) {
        var tabs = (javax.swing.JTabbedPane) frame.getContentPane();
        int workspace=PREFERENCES.getInt("workspace",0);
        if(workspace>=0 && workspace<tabs.getTabCount())tabs.setSelectedIndex(workspace);
        var layout=new java.util.LinkedHashMap<String,javax.swing.JSplitPane>();
        for(int i:new int[]{0,5}){
            var panel=(javax.swing.JPanel)tabs.getComponentAt(i);
            if(panel.getLayout() instanceof java.awt.BorderLayout border
                    && border.getLayoutComponent(java.awt.BorderLayout.CENTER) instanceof javax.swing.JSplitPane split)
                layout.put("divider."+i,split);
        }
        Dimension minimum = frame.getMinimumSize();
        Rectangle saved = new Rectangle(PREFERENCES.getInt("window.x", frame.getX()),
                PREFERENCES.getInt("window.y", frame.getY()),
                Math.max(minimum.width, PREFERENCES.getInt("window.width", frame.getWidth())),
                Math.max(minimum.height, PREFERENCES.getInt("window.height", frame.getHeight())));
        for (var device : GraphicsEnvironment.getLocalGraphicsEnvironment().getScreenDevices()) {
            GraphicsConfiguration configuration = device.getDefaultConfiguration();
            Rectangle screen = configuration.getBounds();
            Rectangle titleBar = new Rectangle(saved.x, saved.y, Math.min(saved.width, 160), 40);
            if (screen.contains(titleBar) && saved.width <= screen.width && saved.height <= screen.height) {
                frame.setBounds(saved);
                break;
            }
        }
        if (flag("window.maximized")) frame.setExtendedState(Frame.MAXIMIZED_BOTH);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowOpened(WindowEvent event){
                layout.forEach((key,split)->{
                    double ratio=PREFERENCES.getDouble(key,-1);
                    if(ratio>=.15 && ratio<=.85 && split.getWidth()>0)split.setDividerLocation(ratio);
                });
            }
            @Override public void windowClosing(WindowEvent event) {
                PREFERENCES.putInt("workspace",tabs.getSelectedIndex());
                layout.forEach((key,split)->{
                    int length=split.getOrientation()==javax.swing.JSplitPane.HORIZONTAL_SPLIT?split.getWidth():split.getHeight();
                    if(length>0 && split.getDividerSize()>0 && split.isShowing())
                        PREFERENCES.putDouble(key,split.getDividerLocation()/(double)length);
                });
                if (frame.isUndecorated()) return;
                int state = frame.getExtendedState();
                putFlag("window.maximized", (state & Frame.MAXIMIZED_BOTH) == Frame.MAXIMIZED_BOTH);
                if (state == Frame.NORMAL) {
                    Rectangle bounds = frame.getBounds();
                    PREFERENCES.putInt("window.x", bounds.x);
                    PREFERENCES.putInt("window.y", bounds.y);
                    PREFERENCES.putInt("window.width", bounds.width);
                    PREFERENCES.putInt("window.height", bounds.height);
                }
            }
        });
    }
}
