package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.regex.Pattern;

import static cybershield.CudaSimulationResult.*;

public final class CudaSimulationOutputParser {
    private static final Pattern SCENARIO_HEADER =
            Pattern.compile("Scenario\\s+CPU\\s+GPU\\s+Match\\s+Expected");
    private static final Pattern SCENARIO_ROW =
            Pattern.compile("(.+?)\\s+(\\d+)\\s+(\\d+)\\s+(YES|NO)\\s+(PASS|FAIL)");

    private static final Pattern TIMING_HEADER =
            Pattern.compile("Scenario\\s+CPU\\s+GPU Spread\\s+GPU Total\\s+Speedup");
    private static final String DECIMAL = "(\\d+\\.\\d+)";
    private static final Pattern TIMING_ROW = Pattern.compile(
            "(.+?)\\s+" + DECIMAL + "\\s+" + DECIMAL + "\\s+" + DECIMAL
                    + "\\s+(?:N/A|" + DECIMAL + "x)");
    private CudaSimulationOutputParser() {}

    public static CudaSimulationResult parse(String output) {
        LaunchGeometry geometry = parseGeometry(output);
        var config = new CudaSimulationConfig(intField(output, "Computers"),
                intField(output, "Simulation steps"), geometry.threadsPerBlock());
        var scenarios = parseScenarios(output, config.middleComputer());
        var timings = parseTimings(output);
        var scenarioTimings = scenarios.stream()
                .map(row -> requireTiming(timings, row.scenario().label(config.middleComputer())))
                .toList();
        var result = new CudaSimulationResult(config, geometry, scenarios, scenarioTimings,
                requireTiming(timings, "Combined total"));
        validate(output, result, timings.size());
        return result;
    }

    private static final String SUCCESS = "All 4 CPU/GPU state comparisons passed.";

    private static void validate(String output, CudaSimulationResult result, int timingRows) {
        var config = result.configuration();
        var geometry = result.geometry();
        require(output.stripTrailing().endsWith("\n" + SUCCESS), "missing success footer");
        require(output.lines().filter(SUCCESS::equals).count() == 1, "duplicate success footer");
        require(output.lines().noneMatch("CPU/GPU verification failed."::equals),
                "contradictory success and failure markers");
        require(field(output, "Initially compromised").equals("Computer 1")
                        && field(output, "Middle defence target").equals("Computer " + config.middleComputer()),
                "incorrect initially compromised computer or middle target");
        require(geometry.blockCount() == config.gpuBlocks()
                        && geometry.configuredThreads() == config.configuredThreads()
                        && geometry.activeThreads() == config.activeThreads()
                        && geometry.unusedThreads() == config.unusedThreads()
                        && geometry.maximumThreadsPerBlock() >= config.blockSize(),
                "launch geometry differs from workload");
        require(result.scenarios().size() == Scenario.values().length
                        && timingRows == Scenario.values().length + 1,
                "incorrect number of scenario or timing rows");

        int reachable = config.steps() + 1;
        double cpu = 0, spread = 0, gpu = 0;
        var seen = java.util.EnumSet.noneOf(Scenario.class);
        for (int i = 0; i < result.scenarios().size(); i++) {
            var row = result.scenarios().get(i);
            require(seen.add(row.scenario()), "duplicate scenario " + row.scenario());
            int expected = switch (row.scenario()) {
                case NO_DEFENCE -> Math.min(reachable, config.computers());
                case ISOLATE_SOURCE -> 1;
                case ISOLATE_MIDDLE, PROTECT_MIDDLE -> Math.min(reachable, config.middleComputer() - 1);
            };
            require(row.statesMatch() && row.expectedStatesMatch()
                            && row.cpuCompromised() == expected && row.gpuCompromised() == expected,
                    "incorrect containment results for " + row.scenario());
            Timing time = result.scenarioTimings().get(i);
            validateTiming(time);
            require(config.steps() != 0 || time.gpuPropagationMilliseconds() == 0,
                    "zero-step workload has nonzero propagation timing");
            cpu += time.cpuMilliseconds();
            spread += time.gpuPropagationMilliseconds();
            gpu += time.gpuTotalMilliseconds();
        }
        Timing total = result.combinedTiming();
        validateTiming(total);
        // Native rows and totals are independently rounded to six decimal places.
        double tolerance = 0.00000251;
        require(Math.abs(total.cpuMilliseconds() - cpu) <= tolerance
                        && Math.abs(total.gpuPropagationMilliseconds() - spread) <= tolerance
                        && Math.abs(total.gpuTotalMilliseconds() - gpu) <= tolerance,
                "combined timing differs from the per-scenario sum");
    }

    private static void validateTiming(Timing timing) {
        double cpu = timing.cpuMilliseconds();
        double spread = timing.gpuPropagationMilliseconds();
        double gpu = timing.gpuTotalMilliseconds();
        require(Double.isFinite(cpu) && Double.isFinite(spread) && Double.isFinite(gpu)
                        && spread <= gpu + 0.000001,
                "invalid CPU or GPU timing");
        if (timing.speedup().isEmpty()) {
            require(gpu == 0, "missing speedup with nonzero GPU timing");
            return;
        }
        double speedup = timing.speedup().getAsDouble();
        // Compare intervals to account for rounding of both timings and the printed ratio.
        double minimum = Math.max(0, cpu - 0.0000005) / (gpu + 0.0000005);
        double maximum = gpu <= 0.0000005
                ? Double.POSITIVE_INFINITY : (cpu + 0.0000005) / (gpu - 0.0000005);
        require(Double.isFinite(speedup) && speedup + 0.00005001 >= minimum
                        && speedup - 0.00005001 <= maximum,
                "speedup differs from CPU and GPU timing");
    }

    private static void require(boolean valid, String message) {
        if (!valid) {
            throw new IllegalArgumentException("Invalid CUDA simulation output: " + message);
        }
    }
    private static Timing requireTiming(Map<String, Timing> timings, String label) {
        Timing result = timings.get(label);
        if (result == null) {
            throw new IllegalArgumentException("Missing CUDA timing row: " + label);
        }
        return result;
    }
    static List<ScenarioResult> parseScenarios(String output, int middle) {
        var rows = new ArrayList<ScenarioResult>();
        for (String line : tableRows(output, SCENARIO_HEADER)) {
            var match = SCENARIO_ROW.matcher(line);
            if (!match.matches()) {
                throw new IllegalArgumentException("Malformed CUDA scenario row: " + line);
            }
            var scenario = parseScenario(match.group(1), middle);
            rows.add(new ScenarioResult(scenario,
                    Integer.parseInt(match.group(2)), Integer.parseInt(match.group(3)),
                    match.group(4).equals("YES"), match.group(5).equals("PASS")));
        }
        return List.copyOf(rows);
    }

    static Map<String, Timing> parseTimings(String output) {
        var timings = new LinkedHashMap<String, Timing>();
        for (String line : tableRows(output, TIMING_HEADER)) {
            if (line.matches("-+")) {
                continue;
            }
            var match = TIMING_ROW.matcher(line);
            if (!match.matches()) {
                throw new IllegalArgumentException("Malformed CUDA timing row: " + line);
            }
            var speedup = match.group(5) == null ? OptionalDouble.empty()
                    : OptionalDouble.of(Double.parseDouble(match.group(5)));
            var timing = new Timing(Double.parseDouble(match.group(2)),
                    Double.parseDouble(match.group(3)), Double.parseDouble(match.group(4)), speedup);
            if (timings.putIfAbsent(match.group(1), timing) != null) {
                throw new IllegalArgumentException("Duplicate CUDA timing row: " + match.group(1));
            }
        }
        return Map.copyOf(timings);
    }
    static LaunchGeometry parseGeometry(String output) {
        return new LaunchGeometry(
                field(output, "GPU"),
                intField(output, "GPU blocks"),
                intField(output, "Threads per block"),
                intField(output, "Configured threads per launch"),
                intField(output, "Active simulation threads"),
                intField(output, "Unused threads per launch"),
                intField(output, "GPU maximum threads per block"));
    }

    private static int intField(String output, String label) {
        try {
            return Integer.parseInt(field(output, label));
        } catch (NumberFormatException failure) {
            throw new IllegalArgumentException("Invalid numeric CUDA field: " + label, failure);
        }
    }

    private static String field(String output, String label) {
        String prefix = label + ":";
        var values = output.lines().map(String::strip).filter(line -> line.startsWith(prefix))
                .map(line -> line.substring(prefix.length()).strip())
                .toList();
        require(values.size() == 1 && !values.get(0).isEmpty(), "missing or duplicate field " + label);
        return values.get(0);
    }
    private static Scenario parseScenario(String label, int middle) {
        for (Scenario scenario : Scenario.values()) {
            if (scenario.label(middle).equals(label)) {
                return scenario;
            }
        }
        throw new IllegalArgumentException("Unknown CUDA scenario: " + label);
    }

    private static List<String> tableRows(String output, Pattern header) {
        var rows = new ArrayList<String>();
        boolean insideTable = false;
        for (String rawLine : output.lines().toList()) {
            String line = rawLine.strip();
            if (insideTable) {
                if (line.isEmpty()) {
                    break;
                }
                rows.add(line);
            } else if (header.matcher(line).matches()) {
                insideTable = true;
            }
        }
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Missing CUDA table rows for " + header.pattern());
        }
        return rows;
    }
}
