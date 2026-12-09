package cybershieldmpi;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.SplittableRandom;

/** Reproducible disjoint seed, isolation and protection sets for synthetic graph runs. */
record GraphScenario(List<Integer> seeds, List<Integer> isolated, List<Integer> protectedNodes) {
    static GraphScenario generate(int size, long seed) {
        if (size < 1 || size > 1000) {
            throw new IllegalArgumentException("A generated scenario needs 1 to 1000 vertices.");
        }
        int[] order = java.util.stream.IntStream.range(0, size).toArray();
        var random = new SplittableRandom(seed);
        for (int position = order.length - 1; position > 0; position--) {
            int swap = random.nextInt(position + 1);
            int vertex = order[position];
            order[position] = order[swap];
            order[swap] = vertex;
        }
        int seeds = Math.max(1, Math.min(4, size / 8));
        int defenses = Math.min((size - seeds) / 2, size / 6);
        return new GraphScenario(slice(order, 0, seeds), slice(order, seeds, defenses),
                slice(order, seeds + defenses, defenses));
    }

    private static List<Integer> slice(int[] order, int start, int count) {
        return Arrays.stream(order, start, start + count).sorted().boxed().toList();
    }
}
