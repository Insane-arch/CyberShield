package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

final class DistributedWorkerService {
    private final NativeProcessExecutor processes = new NativeProcessExecutor();

    void runLoopback(Path classes, int port, int readMillis, int sessions, Consumer<String> output)
            throws IOException, InterruptedException {
        var endpoint = new DistributedConfiguration.Endpoint("127.0.0.1", port);
        if (readMillis < 1 || sessions < 1) {
            throw new IllegalArgumentException("Worker read timeout and session count must be positive.");
        }
        var command = new ArrayList<>(DistributedPrograms.javaCommand(classes, DistributedPrograms.WORKER));
        command.addAll(List.of(endpoint.host(), Integer.toString(endpoint.port()),
                Integer.toString(readMillis), Integer.toString(sessions)));
        processes.executeChecked(command, classes, Duration.ofHours(24), output);
    }
}
