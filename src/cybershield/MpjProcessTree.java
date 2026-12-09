package cybershield;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Tracks only descendants observed from the project-owned launcher process. */
final class MpjProcessTree implements AutoCloseable {
    private static final long POLL_NANOS = TimeUnit.MILLISECONDS.toNanos(25);
    private static final long CLEANUP_NANOS = TimeUnit.MILLISECONDS.toNanos(500);
    private final Process process;
    private final Map<Long, ProcessHandle> children = new LinkedHashMap<>();

    MpjProcessTree(Process process) {
        this.process = process;
    }

    boolean awaitExit(long timeoutNanos) throws InterruptedException {
        long started = System.nanoTime();
        while (process.isAlive()) {
            observe();
            long remaining = timeoutNanos - (System.nanoTime() - started);
            if (remaining <= 0) {
                return false;
            }
            process.waitFor(Math.min(POLL_NANOS, remaining), TimeUnit.NANOSECONDS);
        }
        return true;
    }

    private void observe() {
        children.values().removeIf(child -> !child.isAlive());
        process.descendants().forEach(this::remember);
        for (var child : List.copyOf(children.values())) {
            child.descendants().forEach(this::remember);
        }
    }

    private void remember(ProcessHandle child) {
        children.putIfAbsent(child.pid(), child);
    }

    void stopRemainingChildren() {
        observe();
        var owned = new ArrayList<>(children.values());
        stop(owned);
        awaitShutdown(owned);
    }

    @Override
    public void close() {
        observe();
        var owned = new ArrayList<>(children.values());
        stop(owned);
        ProcessHandle root = process.toHandle();
        if (root.isAlive()) {
            root.destroyForcibly();
            owned.add(root);
        }
        awaitShutdown(owned);
    }

    private static void stop(List<ProcessHandle> processes) {
        for (int index = processes.size() - 1; index >= 0; index--) {
            var process = processes.get(index);
            if (process.isAlive()) {
                process.destroyForcibly();
            }
        }
    }

    private static void awaitShutdown(List<ProcessHandle> processes) {
        long started = System.nanoTime();
        boolean interrupted = Thread.interrupted();
        try {
            while (processes.stream().anyMatch(ProcessHandle::isAlive)) {
                long remaining = CLEANUP_NANOS - (System.nanoTime() - started);
                if (remaining <= 0) {
                    return;
                }
                try {
                    TimeUnit.NANOSECONDS.sleep(Math.min(POLL_NANOS, remaining));
                } catch (InterruptedException failure) {
                    interrupted = true;
                }
            }
        } finally {
            if (interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
