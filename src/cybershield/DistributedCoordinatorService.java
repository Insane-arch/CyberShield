package cybershield;

import java.io.IOException;
import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Consumer;

final class DistributedCoordinatorService {
    static final int COMPUTERS = 100;
    static final int STEPS = 99;

    private final NativeProcessExecutor processes = new NativeProcessExecutor();

    NativeProcessResult executeWithLoopbackWorkers(DistributedConfiguration config, Consumer<String> output)
            throws IOException, InterruptedException {
        var workers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var ready = new ArrayList<CompletableFuture<Void>>();
            var completed = new ArrayList<java.util.concurrent.Future<?>>();
            for (var endpoint : config.endpoints()) {
                var listening = new CompletableFuture<Void>();
                ready.add(listening);
                completed.add(workers.submit(() -> {
                    var startup = new StringBuilder();
                    try {
                        new DistributedWorkerService().runLoopback(config.classes(), endpoint.port(), config.readMillis(), 1,
                                chunk -> {
                                    if (!listening.isDone()) {
                                        startup.append(chunk);
                                        if (startup.indexOf("Waiting for coordinator on 127.0.0.1:" + endpoint.port()) >= 0) {
                                            listening.complete(null);
                                        }
                                    }
                                });
                    } catch (IOException | InterruptedException | RuntimeException failure) {
                        listening.completeExceptionally(failure);
                        throw failure;
                    }
                    return null;
                }));
            }
            CompletableFuture.allOf(ready.toArray(CompletableFuture[]::new)).get(10, TimeUnit.SECONDS);
            NativeProcessResult result = execute(config, output);
            for (var worker : completed) {
                worker.get(5, TimeUnit.SECONDS);
            }
            return result;
        } catch (ExecutionException failure) {
            throw new IOException("Local worker failed. " + failure.getCause().getMessage(), failure.getCause());
        } catch (TimeoutException failure) {
            throw new IOException("Timed out waiting for local workers.", failure);
        } finally {
            workers.shutdownNow();
            workers.close();
        }
    }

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
