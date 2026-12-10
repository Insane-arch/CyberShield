package cybershield;

import java.nio.file.Path;
import java.time.Duration;

public final class MpjClusterIntegrationChecks {

    private MpjClusterIntegrationChecks() {}

    public static void main(String[] args) throws Exception {

        if (args.length < 1 || args.length > 2) {
            throw new IllegalArgumentException(
                    "Supply backend classes and optional machines file.");
        }

        Path classes = Path.of(args[0]);

        Path machines = args.length == 2
                ? Path.of(args[1])
                : null;

        var config = new MpjConfiguration(
                classes,
                2,
                Duration.ofSeconds(90),
                machines);

        System.out.println(
                "Testing: " + config.executionLabel());

        var result = new MpjExecutionService()
                .execute(config, System.out::print);

        DistributedComparison.verify(result);

        int total = result.tasks().stream()
                .mapToInt(task -> task.remote())
                .sum();

        if (result.tasks().size() != 12 || total != 604) {
            throw new AssertionError(
                    "Unexpected MPI simulation results.");
        }

        System.out.println("Verified tasks: 12/12");
        System.out.println("Aggregate total: " + total);
        System.out.println("Device: " + config.device());
        System.out.println("MPI SERVICE INTEGRATION: PASS");
    }
}