package cybershield;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

final class DistributedPrograms {
    static final String COORDINATOR = "cybershield.MultiWorkerCoordinator";
    static final String WORKER = "cybershield.WorkerServer";

    private DistributedPrograms() {}

    static List<String> javaCommand(Path classes, String mainClass) {
        Path classpath = classes.toAbsolutePath().normalize();
        Path entry = classpath.resolve(mainClass.replace('.', '/') + ".class");
        if (!Files.isRegularFile(entry)) {
            throw new IllegalArgumentException("Build the collaborator branch and select its class directory. Missing " + entry);
        }
        return List.of(javaExecutable().toString(), "-Dfile.encoding=UTF-8", "-cp", classpath.toString(), mainClass);
    }

    static Path javaExecutable() {
        Path bin = Path.of(System.getProperty("java.home"), "bin");
        Path windows = bin.resolve("java.exe");
        return Files.isRegularFile(windows) ? windows : bin.resolve("java");
    }
}
