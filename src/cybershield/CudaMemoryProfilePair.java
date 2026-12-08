package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Objects;

record CudaMemoryProfilePair(CudaMemoryProfile baseline, CudaMemoryProfile optimized) {
    CudaMemoryProfilePair {
        Objects.requireNonNull(baseline);
        Objects.requireNonNull(optimized);
    }

    static CudaMemoryProfilePair read(Path baseline, Path optimized) throws IOException {
        return new CudaMemoryProfilePair(CudaMemoryProfile.read(baseline), CudaMemoryProfile.read(optimized));
    }
}
