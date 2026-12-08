package cybershield;

import java.util.List;
import java.util.Objects;
import java.util.stream.IntStream;

record ComparisonWorkload(CpuWorkload.Topology topology, int computers, int steps, int repetitions) {
    static final int MAX_REPETITIONS = 4;
    private static final List<CpuWorkload.Defence> DEFENCES = List.of(
            CpuWorkload.Defence.NONE, CpuWorkload.Defence.ISOLATE, CpuWorkload.Defence.PROTECT);

    ComparisonWorkload {
        Objects.requireNonNull(topology);
        new CpuWorkload(topology, computers, steps, CpuWorkload.Defence.NONE, 1);
        if (repetitions < 1 || repetitions > MAX_REPETITIONS) {
            throw new IllegalArgumentException("Choose between 1 and 4 repetitions of the three scenarios.");
        }
    }

    int tasks() {
        return DEFENCES.size() * repetitions;
    }

    List<CpuWorkload> scenarios(int workers) {
        return IntStream.range(0, tasks())
                .mapToObj(index -> new CpuWorkload(topology, computers, steps, DEFENCES.get(index % DEFENCES.size()), workers))
                .toList();
    }
}
