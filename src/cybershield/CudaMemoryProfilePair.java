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
        var pair = new CudaMemoryProfilePair(CudaMemoryProfile.read(baseline), CudaMemoryProfile.read(optimized));
        pair.verifyCompatibility();
        return pair;
    }

    void verifyCompatibility() throws IOException {
        if (!baseline.repetitions().keySet().equals(optimized.repetitions().keySet())) {
            throw new IOException("Select memory profiles with matching chain sizes, steps, block sizes, warm-ups and CUDA architecture.");
        }
        if (!baseline.repetitions().equals(optimized.repetitions())) {
            throw new IOException("The baseline and optimized profiles have different measured trial sequences.");
        }
    }
}
