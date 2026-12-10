package cybershieldmpi;

import java.util.ArrayList;
import java.util.List;

/** Contiguous ownership of a synthetic chain with one-based global computer IDs. */
public final class ChainPartition {
    public record Boundary(int localComputer, int remoteComputer, int remoteRank) {
    }

    public record Partition(int rank, int firstComputer, int size, List<Boundary> boundaries) {
        public Partition {
            boundaries = List.copyOf(boundaries);
        }

        public int localIndex(int computer) {
            int index = computer - firstComputer;
            if (index < 0 || index >= size) {
                throw new IllegalArgumentException("Computer " + computer + " is outside rank " + rank + ".");
            }
            return index;
        }

        public int computerId(int index) {
            if (index < 0 || index >= size) {
                throw new IllegalArgumentException("Local index " + index + " is outside rank " + rank + ".");
            }
            return firstComputer + index;
        }
    }

    private final int computers;
    private final int ranks;
    private final int base;
    private final int remainder;

    public ChainPartition(int computers, int ranks) {
        if (computers < 3 || computers > 1000 || ranks < 1 || ranks > 12) {
            throw new IllegalArgumentException("Use 3 to 1000 chain computers and 1 to 12 ranks.");
        }
        this.computers = computers;
        this.ranks = ranks;
        base = computers / ranks;
        remainder = computers % ranks;
    }

    public int ownerOf(int computer) {
        if (computer < 1 || computer > computers) {
            throw new IllegalArgumentException("Computer ID is outside the chain.");
        }
        int index = computer - 1;
        int largePartitions = (base + 1) * remainder;
        if (index < largePartitions) {
            return index / (base + 1);
        }
        return remainder + (index - largePartitions) / base;
    }

    public Partition partition(int rank) {
        if (rank < 0 || rank >= ranks) {
            throw new IllegalArgumentException("Rank is outside the communicator.");
        }
        int first = 1 + rank * base + Math.min(rank, remainder);
        int size = base + (rank < remainder ? 1 : 0);
        int last = first + size - 1;
        List<Boundary> boundaries = new ArrayList<>(2);
        if (size > 0) {
            if (first > 1) {
                boundaries.add(new Boundary(first, first - 1, ownerOf(first - 1)));
            }
            if (last < computers) {
                boundaries.add(new Boundary(last, last + 1, ownerOf(last + 1)));
            }
        }
        return new Partition(rank, first, size, boundaries);
    }
}
