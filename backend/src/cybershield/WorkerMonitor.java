package cybershield;

import java.net.InetSocketAddress;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Refreshes configured worker status on demand. Run refresh on a background thread in a GUI. */
public final class WorkerMonitor {
    public record Worker(InetSocketAddress simulationEndpoint, InetSocketAddress healthEndpoint) {
        public Worker {
            WorkerHealth.validateEndpoint(simulationEndpoint);
            WorkerHealth.validateEndpoint(healthEndpoint);
            if (simulationEndpoint.equals(healthEndpoint)) {
                throw new IllegalArgumentException("A health endpoint must differ from the simulation endpoint.");
            }
        }
    }

    public record Status(Worker worker, WorkerHealth.Observation observation, Instant lastResponse,
            boolean recovered) {
        public boolean isResponding() {
            return observation.isResponding();
        }
    }

    public record Report(List<Status> workers) {
        public Report {
            workers = List.copyOf(workers);
        }

        public long respondingWorkers() {
            return workers.stream().filter(Status::isResponding).count();
        }

        public long unavailableWorkers() {
            return workers.size() - respondingWorkers();
        }
    }

    private final List<Worker> workers;
    private final int timeoutMs;
    private volatile Report latest = new Report(List.of());

    public WorkerMonitor(List<Worker> workers, int timeoutMs) {
        this.workers = List.copyOf(workers);
        if (this.workers.isEmpty() || this.workers.size() > 64 || timeoutMs < 1) {
            throw new IllegalArgumentException("Supply 1 to 64 workers and a positive health timeout.");
        }
        this.timeoutMs = timeoutMs;

        Set<InetSocketAddress> simulationEndpoints = new HashSet<>();
        Set<InetSocketAddress> healthEndpoints = new HashSet<>();
        for (Worker worker : this.workers) {
            if (!simulationEndpoints.add(worker.simulationEndpoint()) || !healthEndpoints.add(worker.healthEndpoint())) {
                throw new IllegalArgumentException("Worker simulation and health endpoints must be distinct.");
            }
        }
        if (simulationEndpoints.stream().anyMatch(healthEndpoints::contains)) {
            throw new IllegalArgumentException("A registered simulation endpoint cannot be used for health checks.");
        }
    }

    public Report latest() {
        return latest;
    }

    /** Checks only the registered health endpoints and publishes a complete snapshot. */
    public synchronized Report refresh() throws InterruptedException {
        List<Status> previous = latest.workers();
        List<Status> observations = new ArrayList<>(workers.size());
        for (int index = 0; index < workers.size(); index++) {
            if (Thread.interrupted()) {
                throw new InterruptedException("Worker health refresh interrupted.");
            }
            Worker worker = workers.get(index);
            WorkerHealth.Observation current = WorkerHealth.check(worker.healthEndpoint(), timeoutMs);
            Status old = previous.isEmpty() ? null : previous.get(index);
            Instant lastResponse = old == null ? null : old.lastResponse();
            if (current.isResponding()) {
                lastResponse = current.checkedAt();
            }
            boolean recovered = current.isResponding() && old != null && !old.isResponding();
            observations.add(new Status(worker, current, lastResponse, recovered));
        }
        if (Thread.interrupted()) {
            throw new InterruptedException("Worker health refresh interrupted.");
        }
        latest = new Report(observations);
        return latest;
    }
}
