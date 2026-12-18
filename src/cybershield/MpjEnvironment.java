package cybershield;

import java.nio.file.Files;
import java.nio.file.Path;

record MpjEnvironment(Path home, Path starter) {
    static MpjEnvironment discover() {
        if (Distribution.BUNDLED) return at(Distribution.RESOURCES.resolve("mpj").toString());
        String configured = System.getenv("MPJ_HOME");
        if (configured == null || configured.isBlank()) {
            throw new IllegalArgumentException("Set MPJ_HOME to the MPJ Express installation and restart CyberShield.");
        }
        return at(configured);
    }

    static MpjEnvironment preferred() {
        if (Distribution.BUNDLED) return discover();
        String override = DesktopPreferences.mpjHome();
        if (!override.isBlank()) {
            try {
                return at(override);
            } catch (IllegalArgumentException unavailable) {
                // A removed installation can fall back to the launch environment.
            }
        }
        return discover();
    }

    static MpjEnvironment at(String configured) {
        Path home = Path.of(configured.strip()).normalize();
        if (!home.isAbsolute()) throw new IllegalArgumentException("Choose an absolute MPJ Express directory.");
        Path starter = home.resolve("lib/starter.jar");
        if (!Files.isRegularFile(starter) || !Files.isRegularFile(home.resolve("lib/mpj.jar"))) {
            throw new IllegalArgumentException("MPJ_HOME must contain lib/starter.jar and lib/mpj.jar.");
        }
        return new MpjEnvironment(home, starter);
    }
}
