package cybershield;

import java.util.Optional;

enum ComparisonMode {
    SEQUENTIAL_CPU("Sequential CPU"),
    MULTITHREADED_CPU("Multithreaded CPU"),
    DATA_PARALLEL_CPU("Data-parallel CPU"),
    THREAD_POOL_CPU("Thread-pool CPU"),
    CUDA_GPU("CUDA GPU"),
    TCP_WORKERS("TCP workers"),
    MPI_RANKS("Local MPI ranks");

    private final String label;

    ComparisonMode(String label) {
        this.label = label;
    }

    Optional<String> incompatibility(ComparisonWorkload workload) {
        if ((this == CUDA_GPU || this == TCP_WORKERS || this == MPI_RANKS)
                && workload.topology() != CpuWorkload.Topology.CHAIN) {
            return Optional.of(label + " supports only a chain.");
        }
        if ((this == TCP_WORKERS || this == MPI_RANKS)
                && (workload.computers() != 100 || workload.steps() != 99)) {
            return Optional.of(label + " requires 100 computers and 99 steps.");
        }
        if (this == MPI_RANKS && workload.tasks() != MpjConfiguration.TASKS) {
            return Optional.of("The MPI batch requires four repetitions (12 tasks).");
        }
        return Optional.empty();
    }

    void requireCompatible(ComparisonWorkload workload) {
        incompatibility(workload).ifPresent(message -> { throw new IllegalArgumentException(message); });
    }

    @Override public String toString() {
        return label;
    }
}
