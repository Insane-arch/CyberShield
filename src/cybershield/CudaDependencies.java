package cybershield;

import java.io.IOException;

final class CudaDependencies {
    private CudaDependencies() {}

    static void require(CudaExecutableDetector.FileCheck resource, String action) throws IOException {
        if (!resource.isAvailable()) {
            throw new IOException(problem(resource, action));
        }
    }

    static String problem(CudaExecutableDetector.FileCheck resource, String action) {
        if (Distribution.BUNDLED) action = "Restore the complete package and restart.";
        return resource.path().getFileName() + " is unavailable. " + action
                + System.lineSeparator() + resource.path() + System.lineSeparator() + resource.message();
    }
}
