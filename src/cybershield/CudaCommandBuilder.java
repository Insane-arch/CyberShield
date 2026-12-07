
package cybershield;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * CyberShield - Native CUDA Command Builder
 *
 * Muhammad Hamza Naseer - 247121
 * Sultan Majeed - 247187
 */
public final class CudaCommandBuilder {

    private final ProjectPaths paths;

    public CudaCommandBuilder(ProjectPaths paths) {
        this.paths = Objects.requireNonNull(paths);
    }

    public CudaCommandBuilder() {
        this(ProjectPaths.discover());
    }

    public List<String> build(CudaSimulationConfig config) {

        Objects.requireNonNull(config);

        return List.of(
                paths.getCudaContainmentExecutable().toString(),
                Integer.toString(config.steps()),
                Integer.toString(config.computers()),
                Integer.toString(config.blockSize())
        );
    }

    public List<String> build(
            CudaSimulationConfig config,
            CudaDeviceInfo device
    ) {

        Objects.requireNonNull(config);

        config.validateForDevice(device);

        return build(config);
    }

    public List<String> buildDeviceInfoCommand() {

        return List.of(
                paths.getCudaDeviceInfoExecutable().toString()
        );
    }

    public Path getWorkingDirectory() {

        return paths.getProjectRoot();
    }

    public boolean isExecutableAvailable() {

        return new CudaExecutableDetector(paths)
                .isSimulationExecutableAvailable();
    }

    public String getDisplayCommand(
            CudaSimulationConfig config
    ) {

        List<String> command = build(config);

        return "\"" + command.get(0) + "\" "
                + String.join(
                        " ",
                        command.subList(1, command.size())
                );
    }
}
