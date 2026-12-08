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

    DistributedResult executeWithLoopbackWorkers(DistributedConfiguration config, Consumer<String> output)
            throws IOException, InterruptedException {
        if (config.endpoints().stream().anyMatch(endpoint -> !endpoint.host().equals("127.0.0.1"))) {
            throw new IllegalArgumentException("Managed local workers require 127.0.0.1 for every endpoint.");
        }
        var workers = Executors.newVirtualThreadPerTaskExecutor();
        try {
            var allListening = new CompletableFuture<Void>();
            var remaining = new java.util.concurrent.atomic.AtomicInteger(config.endpoints().size());
            var completed = new ArrayList<java.util.concurrent.Future<?>>();
            for (var endpoint : config.endpoints()) {
                var listening = new CompletableFuture<Void>();
                listening.whenComplete((ignored, failure) -> {
                    if (failure != null) {
                        allListening.completeExceptionally(failure);
                    } else if (remaining.decrementAndGet() == 0) {
                        allListening.complete(null);
                    }
                });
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
            allListening.get(10, TimeUnit.SECONDS);
            DistributedResult result = execute(config, output);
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

    DistributedResult execute(DistributedConfiguration config, Consumer<String> output)
            throws IOException, InterruptedException {
        var command = new ArrayList<>(DistributedPrograms.javaCommand(config.classes(), DistributedPrograms.COORDINATOR));
        command.add(1, "-Dcybershield.connectTimeoutMs=" + config.connectMillis());
        command.add(2, "-Dcybershield.readTimeoutMs=" + config.readMillis());
        for (var endpoint : config.endpoints()) {
            command.add(endpoint.host());
            command.add(Integer.toString(endpoint.port()));
        }
        return parse(processes.executeChecked(command, config.classes(), config.timeout(), output), config);
    }

    static DistributedResult parse(NativeProcessResult output, DistributedConfiguration config) throws IOException {
        String[] scenarios = {"No defence", "Isolate Computer 1", "Protect Computer 51"};
        var defences = CpuWorkload.Defence.values();
        int[] expected = {100, 1, 50};
        var tasks = new ArrayList<DistributedResult.Task>();
        for (int index = 0; index < scenarios.length; index++) {
            var endpoint = config.endpoints().get(index);
            var row = java.util.regex.Pattern.compile("^\\s*" + java.util.regex.Pattern.quote(scenarios[index])
                    + "\\s+" + java.util.regex.Pattern.quote(endpoint.label()) + "\\s+(\\d+)\\s+(\\d+)\\s+YES\\s*$",
                    java.util.regex.Pattern.CASE_INSENSITIVE);
            var rows = output.getOutputLines().stream().map(row::matcher).filter(java.util.regex.Matcher::matches).toList();
            if (rows.size() != 1 || !rows.getFirst().group(1).equals(Integer.toString(expected[index]))
                    || !rows.getFirst().group(2).equals(Integer.toString(expected[index]))) {
                throw new IOException("Missing or unverified coordinator result for " + endpoint.label() + ".");
            }
            tasks.add(new DistributedResult.Task(index + 1, endpoint.label(), defences[index], expected[index], expected[index]));
        }
        return new DistributedResult(COMPUTERS, STEPS, output.getDuration(), tasks);
    }
}
