package cybershield;

import java.util.List;

record ComparisonRun(ComparisonRequest request, ComparisonResult reference, List<Row> rows, String note) {
    record Row(ComparisonMode mode, ComparisonResult result, ComparisonCorrectness correctness, String failure) {
        static Row failed(ComparisonMode mode, String reason) {
            return new Row(mode, null, null, reason);
        }

        boolean verified() {
            return correctness != null && correctness.verified();
        }
    }

    ComparisonRun {
        rows = List.copyOf(rows);
    }
}
