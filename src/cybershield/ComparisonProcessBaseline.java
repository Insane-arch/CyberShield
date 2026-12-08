package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.List;

public final class ComparisonProcessBaseline {
    private ComparisonProcessBaseline() {}

    static ComparisonResult measure(ComparisonResult reference) throws IOException, InterruptedException {
        var workload = reference.workload();
        var command = List.of(DistributedPrograms.javaExecutable().toString(), "-Dfile.encoding=UTF-8",
                "-cp", System.getProperty("java.class.path"), ComparisonProcessBaseline.class.getName(),
                workload.topology().name(), Integer.toString(workload.computers()),
                Integer.toString(workload.steps()), Integer.toString(workload.repetitions()));
        var process = new NativeProcessExecutor().executeChecked(command, Path.of(".").toAbsolutePath().normalize());
        if (!process.getOutputLines().contains(line(reference))) {
            throw new IOException("The subprocess baseline did not verify against the in-process baseline.");
        }
        var timings = new EnumMap<>(reference.timings());
        timings.put(ComparisonTiming.PROCESS, process.getDuration());
        return new ComparisonResult(reference.mode(), workload, reference.tasks(), timings, reference.parallelism(), false);
    }

    public static void main(String[] args) throws InterruptedException {
        if (args.length != 4) {
            throw new IllegalArgumentException("Supply topology, computer count, step count and repetitions.");
        }
        var workload = new ComparisonWorkload(CpuWorkload.Topology.fromArgument(args[0]),
                Integer.parseInt(args[1]), Integer.parseInt(args[2]), Integer.parseInt(args[3]));
        System.out.println(line(new ComparisonCpuService().sequential(workload)));
    }

    private static String line(ComparisonResult result) {
        return "Sequential totals " + result.tasks().stream().map(ComparisonResult.Task::compromised).toList();
    }
}
