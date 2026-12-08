package cybershield;

import java.util.ArrayList;
import java.util.List;

final class CudaBenchmarkCommand {
    private CudaBenchmarkCommand() {}

    static List<String> build(ProjectPaths paths, CudaBenchmarkConfig config) {
        var command = new ArrayList<>(List.of("powershell.exe", "-NoLogo", "-NoProfile",
                "-NonInteractive", "-File", paths.getCudaBenchmarkScript().toString(),
                "-Computers", Integer.toString(config.computers()),
                "-Trials", Integer.toString(config.trials()),
                "-Warmups", Integer.toString(config.warmups()),
                "-BlockSize", Integer.toString(config.blockSize())));
        config.trialCsv().ifPresent(path -> {
            command.add("-TrialCsvPath");
            command.add(path.toString());
        });
        config.summaryCsv().ifPresent(path -> {
            command.add("-SummaryCsvPath");
            command.add(path.toString());
        });
        return List.copyOf(command);
    }
}
