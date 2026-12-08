package cybershield;

import java.util.Locale;
import java.util.Objects;

record CpuWorkload(Topology topology, int computers, int steps, Defence defence, int workers) {
    static final int MIN_COMPUTERS = 3;
    static final int MAX_COMPUTERS = 1000;
    static final int MAX_STEPS = 1000;

    enum Topology {
        CHAIN, RING, STAR;

        static Topology fromArgument(String text) {
            try {
                return valueOf(text.toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException failure) {
                throw new IllegalArgumentException("Topology must be chain, ring or star.", failure);
            }
        }
    }

    enum Defence {
        NONE(NetworkFactory.NO_DEFENCE), ISOLATE(NetworkFactory.ISOLATION), PROTECT(NetworkFactory.PROTECTION);

        private final int scenario;

        Defence(int scenario) {
            this.scenario = scenario;
        }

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
