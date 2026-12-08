package cybershield;

import java.io.IOException;
import java.util.List;

final class CudaBlockHardware {
    private CudaBlockHardware() {}

    static CudaDeviceInfo activeDevice(ProjectPaths paths) throws IOException, InterruptedException {
        var inventory = new CudaDeviceInfoService(paths).retrieveChecked();
        if (inventory.deviceCount() == 0) {
            throw new IOException("No CUDA device is available for block-size benchmarking.");
        }
        return inventory.getDevice(0);
    }

    static List<Integer> supportedBlockSizes(CudaDeviceInfo device) {
        return CudaSimulationConfig.SUPPORTED_BLOCK_SIZES.stream()
                .filter(size -> new CudaSimulationConfig(CudaSimulationConfig.MIN_COMPUTERS, 0, size)
                        .isCompatibleWith(device))
                .toList();
    }
}
