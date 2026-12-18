package cybershield;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.function.Consumer;

final class MpjExecutionService {

    private static final String MAIN =
            "cybershieldmpi.BatchSimulation";

    private static final Pattern ROW = Pattern.compile(
            "^\\s*(\\d{1,2})\\s+(\\d{1,2})\\s+"
            + "(No defence|Isolation|Protection)"
            + "\\s+(\\d{1,3})\\s+(\\d{1,3})"
            + "\\s+(\\d{1,3})\\s+(PASS|FAIL)\\s*$");


    DistributedResult execute(
            MpjConfiguration config,
            Consumer<String> output)
            throws IOException, InterruptedException {

        var environment = MpjEnvironment.preferred();
        var processes = new NativeProcessExecutor(java.util.Map.of("MPJ_HOME", environment.home().toString(),
                "JAVA_HOME", System.getProperty("java.home"), "PATH", DistributedPrograms.javaExecutable().getParent()
                        + java.io.File.pathSeparator + System.getenv("PATH")));
        var core = config.classes();
        var mpi = core.resolve("mpi");

        if (!Files.isRegularFile(
                mpi.resolve("cybershieldmpi/BatchSimulation.class"))
                || !Files.isRegularFile(
                core.resolve("cybershield/ScenarioTask.class"))) {

            throw new IllegalArgumentException(
                    "Build the collaborator MPJ backend "
                    + "and select its out directory.");
        }

        List<String> command = new ArrayList<>();

        command.add(DistributedPrograms.javaExecutable().toString());
        command.add("-Dfile.encoding=UTF-8");

        if (config.cluster()) {
            command.add("-Djava.net.preferIPv4Stack=true");
        }

        command.add("-jar");
        command.add(environment.starter().toString());

        command.add("-np");
        command.add(Integer.toString(config.ranks()));

        command.add("-dev");
        command.add(config.device());

        if (config.cluster()) {
            command.add("-machinesfile");
            command.add(config.machinesFile().toString());

            command.add("-wdir");
            command.add(config.workingDirectory().toString());
        }

        command.add("-cp");
        command.add(mpi + File.pathSeparator + core);

        command.add(MAIN);

        if (output != null) {
            output.accept("CyberShield MPI execution: "
                    + config.executionLabel()
                    + System.lineSeparator());
        }

        var result = processes.executeChecked(
                command,
                config.workingDirectory(),
                config.timeout(),
                output);

        if (config.cluster()
                && !result.getOutputLines().contains(
                "Execution mode: niodev cluster configuration; no speedup measured.")) {

            throw new IOException(
                    "Cluster execution mode was not confirmed "
                    + "by the collaborator backend.");
        }

        return parse(result, config);
    }

    static DistributedResult parse(
            NativeProcessResult result,
            MpjConfiguration config)
            throws IOException {

        var tasks = new ArrayList<DistributedResult.Task>();

        String[] scenarios = {
                "No defence",
                "Isolation",
                "Protection"
        };

        var defences = CpuWorkload.Defence.values();
        int[] expected = {100, 1, 50};

        int owner = 0;
        int remaining = tasksForRank(owner, config.ranks());

        for (String line : result.getOutputLines()) {

            var row = ROW.matcher(line);

            if (!row.matches()) {
                continue;
            }

            int index = tasks.size();

            if (remaining == 0) {
                remaining = tasksForRank(
                        ++owner, config.ranks());
            }

            int scenario = index % scenarios.length;
            String count = Integer.toString(expected[scenario]);

            if (index >= MpjConfiguration.TASKS
                    || !row.group(1).equals(
                            Integer.toString(index + 1))
                    || !row.group(2).equals(
                            Integer.toString(owner))
                    || !row.group(3).equals(scenarios[scenario])
                    || !row.group(4).equals(count)
                    || !row.group(5).equals(count)
                    || !row.group(6).equals(count)
                    || !row.group(7).equals("PASS")) {

                throw new IOException(
                        "Unverified MPI result for task "
                        + (index + 1) + ".");
            }

            int local = Integer.parseInt(row.group(4));
            int remote = Integer.parseInt(row.group(5));

            tasks.add(new DistributedResult.Task(
                    index + 1,
                    "Rank " + owner,
                    defences[scenario],
                    local,
                    remote));

            remaining--;
        }

        List<String> output = result.getOutputLines();

        if (tasks.size() != MpjConfiguration.TASKS
                || !output.contains(
                        "Ranks: " + config.ranks())
                || !output.contains(
                        "Computers per task: "
                        + MpjConfiguration.COMPUTERS)
                || !output.contains(
                        "Steps per task: "
                        + MpjConfiguration.STEPS)
                || !output.contains(
                        "All 12 batch results match local and expected totals.")) {

            throw new IOException(
                    "MPI output did not contain "
                    + "a complete verified batch.");
        }

        return new DistributedResult(
                MpjConfiguration.COMPUTERS,
                MpjConfiguration.STEPS,
                result.getDuration(),
                tasks);
    }

    private static int tasksForRank(int owner, int ranks) {
        return MpjConfiguration.TASKS / ranks
                + (owner < MpjConfiguration.TASKS % ranks
                ? 1 : 0);
    }
}