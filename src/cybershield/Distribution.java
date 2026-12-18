package cybershield;

import java.io.IOException;
import java.nio.file.*;
import java.util.Properties;
import java.util.prefs.*;

/** Installed files are immutable. Only portable builds opt into a movable data directory. */
final class Distribution {
    static final boolean BUNDLED = Boolean.getBoolean("cybershield.standalone");
    static final Path HOME = Path.of(System.getProperty("java.home")).getParent();
    static final Path RESOURCES = HOME.resolve("app/resources");
    static final boolean PORTABLE = BUNDLED && Files.isRegularFile(HOME.resolve("portable.flag"));
    static final Path DATA = dataDirectory();

    static {
        if (BUNDLED) {
            try { Files.createDirectories(DATA.resolve("out")); }
            catch (IOException e) { System.err.println(e); }
        }
    }

    private static Path dataDirectory() {
        if (PORTABLE) {
            try {
                Path data = Files.createDirectories(HOME.resolve("data"));
                Files.delete(Files.createTempFile(data, "write", ".tmp"));
                return data;
            } catch (IOException ignored) { /* read-only drive */ }
        }
        String local = System.getenv("LOCALAPPDATA");
        return local == null || local.isBlank() ? Path.of(System.getProperty("user.home"), ".cybershield")
                : Path.of(local, "CyberShield");
    }

    static Preferences preferences() {
        return PORTABLE ? new Portable(DATA.resolve("preferences.properties"))
                : Preferences.userNodeForPackage(DesktopPreferences.class);
    }

    static final class Portable extends AbstractPreferences {
        private final Properties values = new Properties();
        private final Path path;

        Portable(Path path) {
            super(null, "");
            this.path = path;
            if (Files.exists(path)) {
                try (var in = Files.newInputStream(path)) { values.load(in); }
                catch (IOException | IllegalArgumentException e) { System.err.println(e); }
            }
        }

        protected String getSpi(String key) { return values.getProperty(key); }
        protected void putSpi(String key, String value) { values.setProperty(key,value); save(); }
        protected void removeSpi(String key) { values.remove(key); save(); }
        protected String[] keysSpi() { return values.stringPropertyNames().toArray(String[]::new); }
        protected String[] childrenNamesSpi() { return new String[0]; }
        protected AbstractPreferences childSpi(String name) { throw new UnsupportedOperationException(); }
        protected void removeNodeSpi() { throw new UnsupportedOperationException(); }
        protected void syncSpi() {}
        private void save() {
            try { flushSpi(); } catch (BackingStoreException e) { System.err.println(e); }
        }
        protected void flushSpi() throws BackingStoreException {
            try {
                Path temp = Files.createTempFile(path.getParent(), "prefs", ".tmp");
                try {
                    try (var out = Files.newOutputStream(temp)) { values.store(out, "CyberShield"); }
                    Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING);
                } finally { Files.deleteIfExists(temp); }
            } catch (IOException e) { throw new BackingStoreException(e); }
        }
    }
}
