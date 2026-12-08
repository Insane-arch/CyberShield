package cybershield;

import java.io.IOException;
import java.util.ArrayList;
import java.util.function.Consumer;

final class DistributedCoordinatorService {
    static final int COMPUTERS = 100;
    static final int STEPS = 99;

    private final NativeProcessExecutor processes = new NativeProcessExecutor();

    NativeProcessResult execute(DistributedConfiguration config, Consumer<String> output)
            throws IOException, InterruptedException {
        var command = new ArrayList<>(DistributedPrograms.javaCommand(config.classes(), DistributedPrograms.COORDINATOR));
        command.add(1, "-Dcybershield.connectTimeoutMs=" + config.connectMillis());
        command.add(2, "-Dcybershield.readTimeoutMs=" + config.readMillis());
        for (var endpoint : config.endpoints()) {
            command.add(endpoint.host());
            command.add(Integer.toString(endpoint.port()));
        }
        return processes.executeChecked(command, config.classes(), config.timeout(), output);
    }
}
