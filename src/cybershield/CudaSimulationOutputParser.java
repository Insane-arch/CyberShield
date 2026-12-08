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
        return new CudaSimulationResult(config, geometry, scenarios, scenarioTimings,
                requireTiming(timings, "Combined total"));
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
        return output.lines().map(String::strip).filter(line -> line.startsWith(prefix))
                .map(line -> line.substring(prefix.length()).strip())
                .filter(value -> !value.isEmpty()).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Missing CUDA field: " + label));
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
