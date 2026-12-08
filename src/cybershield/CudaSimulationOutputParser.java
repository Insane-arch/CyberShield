package cybershield;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static cybershield.CudaSimulationResult.*;

public final class CudaSimulationOutputParser {
    private static final Pattern SCENARIO_HEADER =
            Pattern.compile("Scenario\\s+CPU\\s+GPU\\s+Match\\s+Expected");
    private static final Pattern SCENARIO_ROW =
            Pattern.compile("(.+?)\\s+(\\d+)\\s+(\\d+)\\s+(YES|NO)\\s+(PASS|FAIL)");

    private CudaSimulationOutputParser() {}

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
