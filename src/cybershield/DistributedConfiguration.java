package cybershield;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

record DistributedConfiguration(Path classes, List<Endpoint> endpoints, int connectMillis, int readMillis) {
    static final int WORKER_COUNT = 3;

    record Endpoint(String host, int port) {
        Endpoint {
            host = host.strip();
            if (host.startsWith("[") && host.endsWith("]")) {
                host = host.substring(1, host.length() - 1);
            }
            if (host.isBlank() || host.chars().anyMatch(Character::isWhitespace)) {
                throw new IllegalArgumentException("Enter a host name or IP address for every worker.");
            }
            if (port < 1 || port > 65535) {
                throw new IllegalArgumentException("Worker ports must be between 1 and 65535.");
            }
        }

        String label() {
            return (host.contains(":") ? "[" + host + "]" : host) + ":" + port;
        }
    }

    DistributedConfiguration {
        classes = Objects.requireNonNull(classes).toAbsolutePath().normalize();
        endpoints = List.copyOf(endpoints);
        if (endpoints.size() != WORKER_COUNT) {
            throw new IllegalArgumentException("The coordinator requires three worker endpoints.");
        }
        if (endpoints.stream().map(endpoint -> endpoint.label().toLowerCase(Locale.ROOT)).distinct().count()
                != WORKER_COUNT) {
            throw new IllegalArgumentException("The worker endpoints must be distinct.");
        }
        if (connectMillis < 1 || readMillis < 1) {
            throw new IllegalArgumentException("Connection and read timeouts must be positive.");
        }
        if (Duration.ofMillis(5000L + connectMillis + readMillis).compareTo(NativeProcessExecutor.MAXIMUM_TIMEOUT) > 0) {
            throw new IllegalArgumentException("The combined worker timeouts exceed the process limit.");
        }
    }

    Duration timeout() {
        return Duration.ofMillis(5000L + connectMillis + readMillis);
    }
}
