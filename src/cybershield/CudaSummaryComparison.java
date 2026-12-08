package cybershield;

import java.util.OptionalDouble;

record CudaSummaryComparison(double firstMedian, double secondMedian) {
    static CudaSummaryComparison compare(CudaBenchmarkSummary first, CudaBenchmarkSummary second,
                                         CudaBenchmarkSummary.Metric metric) {
        if (first.workload().computers() != second.workload().computers()
                || first.workload().steps() != second.workload().steps()) {
            throw new IllegalArgumentException("Choose configurations with the same computer and step counts.");
        }
        return new CudaSummaryComparison(first.statistics(metric).median(), second.statistics(metric).median());
    }

    double difference() {
        return secondMedian - firstMedian;
    }

    OptionalDouble ratio() {
        return secondMedian == 0 ? OptionalDouble.empty() : OptionalDouble.of(firstMedian / secondMedian);
    }
}
