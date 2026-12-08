package cybershield;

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

    @Override public String toString() {
        return label;
    }
}
