package cybershieldmpi;

public final class MpiMicrobenchmarkChecks {
    public static void main(String[] args) {
        long[] samples = {9, 3, 1, 7};
        var summary = MpiMicrobenchmark.summarize(samples);
        if (summary.minimumNanos() != 1 || summary.medianNanos() != 5 || summary.p95Nanos() != 9
                || summary.maximumNanos() != 9 || summary.meanNanos() != 5 || samples[0] != 9
                || MpiMicrobenchmark.effectiveMiBPerSecond(262_144, 1e9).orElseThrow() != 1
                || MpiMicrobenchmark.effectiveMiBPerSecond(1, 0).isPresent()) {
            throw new AssertionError("MPI latency or bandwidth formula returned an incorrect value.");
        }
        System.out.println("PASS: MPI microbenchmark summary formulas");
    }
}
