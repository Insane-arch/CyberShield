package cybershield;

import java.util.List;

record RecordedBenchmark(boolean comparison, List<Row> rows) {
    record Row(String mode, String scope, String scenario, Integer trial, Long elapsedNanos,
               Integer parallelism, Double speedup, Double efficiency, String verification) {
        Row {
            if (mode == null || mode.isBlank() || scope == null || scope.isBlank() || scenario == null
                    || verification == null || (trial != null && trial < 1)
                    || (elapsedNanos != null && elapsedNanos < 0) || (parallelism != null && parallelism < 1)
                    || !validMetric(speedup) || !validMetric(efficiency)) {
                throw new IllegalArgumentException("Invalid benchmark history row.");
            }
        }

        private static boolean validMetric(Double metric) {
            return metric == null || Double.isFinite(metric) && metric >= 0;
        }
    }

    RecordedBenchmark {
        rows = List.copyOf(rows);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("A recorded benchmark must contain results.");
        }
    }
}
