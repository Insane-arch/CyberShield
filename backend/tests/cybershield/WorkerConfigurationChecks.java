package cybershield;

import java.net.InetAddress;
import java.net.InetSocketAddress;

public final class WorkerConfigurationChecks {
    private static void expectInvalid(InetSocketAddress endpoint, int timeout, int sessions) {
        try {
            new WorkerServer.Configuration(endpoint, timeout, sessions);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Accepted invalid worker configuration for " + endpoint
                + " with timeout " + timeout + " and maximum sessions " + sessions);
    }

    private static void verifyEndpointWhitespace() {
        var config = WorkerServer.Configuration.fromArguments(new String[] {"  127.0.0.1\t", "5000"});
        if (!config.endpoint().equals(new InetSocketAddress("127.0.0.1", 5000))) {
            throw new AssertionError("Padded bind address did not normalize: " + config.endpoint());
        }
        expectInvalidArguments("Bind address cannot be empty", " ");
        expectInvalidArguments("Port must be a positive integer", "127.0.0.1", " 5000 ");
    }

    private static void expectInvalidArguments(String diagnostic, String... args) {
        try {
            WorkerServer.Configuration.fromArguments(args);
            throw new AssertionError("Accepted invalid arguments: " + java.util.Arrays.toString(args));
        } catch (IllegalArgumentException expected) {
            if (!expected.getMessage().contains(diagnostic)) {
                throw new AssertionError("Expected diagnostic: " + diagnostic, expected);
            }
        }
    }

    private static void verifyMalformedPeers() {
        for (String peers : new String[] {"", "127.0.0.1,", "localhost", "127.0.0.256", ":::1",
                "127.0.0.1,".repeat(64) + "127.0.0.1"}) {
            try {
                WorkerServer.allowedPeers(peers);
                throw new AssertionError("Accepted malformed peer configuration: " + peers);
            } catch (IllegalArgumentException expected) {
                // Invalid peer configuration must fail before opening a simulation listener.
            }
        }
    }

    private static void verifyDuplicatePeers() {
        var peers = WorkerServer.allowedPeers("127.0.0.1, ::ffff:127.0.0.1, 127.0.0.1 ");
        var expected = java.util.Set.of(InetAddress.ofLiteral("127.0.0.1"));
        if (!peers.equals(expected)) {
            throw new AssertionError("Expected one normalized peer, received " + peers);
        }
    }

    private static void verifyMissingValues() {
        var defaults = WorkerServer.Configuration.fromArguments(new String[0]);
        if (defaults.endpoint().getPort() != 5000 || defaults.readTimeoutMs() != 10000
                || defaults.maxSessions() != 1 || defaults.healthPort() != 0) {
            throw new AssertionError("Omitted optional worker options changed defaults: " + defaults);
        }
        expectInvalidArguments("Port must be a positive integer", "127.0.0.1", "");
        expectInvalidArguments("Read timeout must be a positive integer", "127.0.0.1", "5000", "");
        expectInvalidArguments("Maximum sessions must be a positive integer", "127.0.0.1", "5000", "1000", "");
        expectInvalidArguments("Health port must be a positive integer", "127.0.0.1", "5000", "1000", "1", "");
    }

    public static void main(String[] args) {
        verifyMalformedPeers();
        verifyDuplicatePeers();
        verifyMissingValues();
        verifyEndpointWhitespace();
        expectInvalidArguments("Too many arguments", "127.0.0.1", "5000", "1000", "1", "5001", "extra");
        String overflow = "2147483648";
        expectInvalidArguments("Port must be a positive integer", "127.0.0.1", overflow);
        expectInvalidArguments("Read timeout must be a positive integer", "127.0.0.1", "5000", overflow);
        expectInvalidArguments("Maximum sessions must be a positive integer", "127.0.0.1", "5000", "1000", overflow);
        expectInvalidArguments("Health port must be a positive integer", "127.0.0.1", "5000", "1000", "1", overflow);
        InetAddress loopback = InetAddress.getLoopbackAddress();
        var endpoint = new InetSocketAddress(loopback, 65535);
        var configuration = new WorkerServer.Configuration(endpoint, 1, 1);
        if (!configuration.endpoint().equals(endpoint) || configuration.readTimeoutMs() != 1
                || configuration.maxSessions() != 1) {
            throw new AssertionError("Worker configuration did not retain validated settings");
        }
        try {
            new WorkerServer.Configuration(endpoint, 1, 1, endpoint.getPort());
            throw new AssertionError("Accepted the simulation port as the health port.");
        } catch (IllegalArgumentException expected) {
            if (!expected.getMessage().contains("differ from the simulation port")) {
                throw new AssertionError("Wrong health port diagnostic", expected);
            }
        }
        expectInvalid(new InetSocketAddress(loopback, 0), 1, 1);
        expectInvalid(InetSocketAddress.createUnresolved("worker.invalid", 5000), 1, 1);
        expectInvalid(endpoint, 0, 1);
        expectInvalid(endpoint, -1, 1);
        expectInvalid(endpoint, 1, 0);
        expectInvalid(endpoint, 1, -1);
        System.out.println("PASS: Worker configuration preserves valid settings and rejects invalid values");
    }
}
