package cybershieldmpi;

import cybershield.NetworkFactory;

/** Compromise state for the computers owned by one rank. */
final class PartitionState {
    private final ChainPartition.Partition partition;
    private final int isolated;
    private final int protectedComputer;
    private int[] current;
    private int[] next;

    PartitionState(ChainPartition.Partition partition, int computers, int scenario) {
        this.partition = partition;
        isolated = scenario == NetworkFactory.ISOLATION ? 1 : 0;
        protectedComputer = scenario == NetworkFactory.PROTECTION ? computers / 2 + 1 : 0;
        current = new int[partition.size()];
        next = new int[partition.size()];
        if (current.length > 0 && partition.firstComputer() == 1) {
            current[0] = 1;
        }
    }

    int activeAt(int index) {
        return current[index] == 1 && partition.computerId(index) != isolated ? 1 : 0;
    }

    void boundaryState(int[] outgoing) {
        if (current.length > 0) {
            outgoing[0] = activeAt(0);
            outgoing[1] = activeAt(current.length - 1);
        }
    }

    void step(int leftActive, int rightActive) {
        for (int index = 0; index < current.length; index++) {
            int computer = partition.computerId(index);
            int left = index == 0 ? leftActive : activeAt(index - 1);
            int right = index == current.length - 1 ? rightActive : activeAt(index + 1);
            boolean canCompromise = computer != isolated && computer != protectedComputer;
            next[index] = current[index] == 1 || (canCompromise && (left == 1 || right == 1)) ? 1 : 0;
        }
        int[] previous = current;
        current = next;
        next = previous;
    }

    int[] snapshot() {
        return current.clone();
    }
}
