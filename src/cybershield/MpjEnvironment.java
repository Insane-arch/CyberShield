package cybershield;

import java.nio.file.Files;
import java.nio.file.Path;

record MpjEnvironment(Path home, Path starter) {
    static MpjEnvironment discover() {
        String configured = System.getenv("MPJ_HOME");
        if (configured == null || configured.isBlank()) {
            throw new IllegalArgumentException("Set MPJ_HOME to the MPJ Express installation and restart CyberShield.");
        }
        Path home = Path.of(configured).toAbsolutePath().normalize();
        Path starter = home.resolve("lib/starter.jar");
        if (!Files.isRegularFile(starter) || !Files.isRegularFile(home.resolve("lib/mpj.jar"))) {
            throw new IllegalArgumentException("MPJ_HOME must contain lib/starter.jar and lib/mpj.jar.");
        }
        return new MpjEnvironment(home, starter);
    }
}
