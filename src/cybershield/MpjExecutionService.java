package cybershield;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import java.util.function.Consumer;

final class MpjExecutionService {
    private static final String MAIN = "cybershieldmpi.BatchSimulation";
    private final NativeProcessExecutor processes = new NativeProcessExecutor();

    NativeProcessResult execute(MpjConfiguration config, Consumer<String> output)
            throws IOException, InterruptedException {
        var environment = MpjEnvironment.discover();
        var core = config.classes();
        var mpi = core.resolve("mpi");
        if (!Files.isRegularFile(mpi.resolve("cybershieldmpi/BatchSimulation.class"))
                || !Files.isRegularFile(core.resolve("cybershield/ScenarioTask.class"))) {
            throw new IllegalArgumentException("Run the collaborator MPJ build and select its out class directory.");
        }
        return processes.executeChecked(List.of(DistributedPrograms.javaExecutable().toString(), "-Dfile.encoding=UTF-8",
                "-jar", environment.starter().toString(), "-np", Integer.toString(config.ranks()), "-dev", "multicore",
                "-cp", mpi + File.pathSeparator + core, MAIN), core, config.timeout(), output);
    }
}
