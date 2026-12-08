package cybershield;

import java.util.Locale;
import java.util.Objects;

record CpuWorkload(Topology topology, int computers, int steps, Defence defence, int workers) {
    static final int MIN_COMPUTERS = 3;
    static final int MAX_COMPUTERS = 1000;
    static final int MAX_STEPS = 1000;

    enum Topology {
        CHAIN("Chain"), RING("Ring"), STAR("Star");

        private final String label;

        Topology(String label) { this.label = label; }

        @Override public String toString() { return label; }

        static Topology fromArgument(String text) {
            try {
                return valueOf(text.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException failure) {
                throw new IllegalArgumentException("Topology must be chain, ring or star.", failure);
            }
        }
    }

    enum Defence {
        NONE(NetworkFactory.NO_DEFENCE, "No defence"), ISOLATE(NetworkFactory.ISOLATION, "Isolate source"),
        PROTECT(NetworkFactory.PROTECTION, "Protect middle");

        private final int scenario;
        private final String label;

        Defence(int scenario, String label) {
            this.scenario = scenario;
            this.label = label;
        }

        @Override public String toString() { return label; }

        static Defence fromArgument(String text) {
            try {
                return valueOf(text.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException failure) {
                throw new IllegalArgumentException("Defence must be none, isolate or protect.", failure);
            }
        }
    }

    CpuWorkload {
        Objects.requireNonNull(topology);
        Objects.requireNonNull(defence);
        if (computers < MIN_COMPUTERS || computers > MAX_COMPUTERS) {
            throw new IllegalArgumentException("Computers must be between 3 and 1000.");
        }
        if (steps < 0 || steps > MAX_STEPS) {
            throw new IllegalArgumentException("Steps must be between 0 and 1000.");
        }
        if (workers < 1 || workers > maximumWorkers(computers)) {
            throw new IllegalArgumentException("Workers must be between 1 and " + maximumWorkers(computers) + ".");
        }
    }

    static int maximumWorkers(int computers) {
        return Math.min(computers, 32);
    }

    Network createNetwork() {
        return switch (topology) {
            case CHAIN -> NetworkFactory.createChainScenario(computers, defence.scenario);
            case RING -> NetworkFactory.createRingScenario(computers, defence.scenario);
            case STAR -> NetworkFactory.createStarScenario(computers, defence.scenario);
        };
    }
}
