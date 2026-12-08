package cybershield;

import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

record ComparisonRequest(ComparisonWorkload workload, Set<ComparisonMode> modes,
                         int cpuWorkers, int cudaBlockSize, DistributedConfiguration tcp,
                         boolean manageWorkers, MpjConfiguration mpi) {
    ComparisonRequest {
        Objects.requireNonNull(workload);
        var selection = EnumSet.of(ComparisonMode.SEQUENTIAL_CPU);
        selection.addAll(modes);
        modes = Set.copyOf(selection);
        for (var mode : modes) {
            mode.requireCompatible(workload);
        }
        if (cpuWorkers < 1 || cpuWorkers > CpuWorkload.maximumWorkers(workload.computers())) {
            throw new IllegalArgumentException("Choose a CPU worker count valid for the network size.");
        }
        if (modes.contains(ComparisonMode.CUDA_GPU)) {
            CudaSimulationConfig.validateBlockSize(cudaBlockSize);
        }
        if (modes.contains(ComparisonMode.TCP_WORKERS) && tcp == null) {
            throw new IllegalArgumentException("Configure the three worker endpoints first.");
        }
        if (modes.contains(ComparisonMode.MPI_RANKS) && mpi == null) {
            throw new IllegalArgumentException("Configure the collaborator classes and MPI rank count first.");
        }
    }
}
