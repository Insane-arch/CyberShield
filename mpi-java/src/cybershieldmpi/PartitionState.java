package cybershieldmpi;

import cybershield.NetworkFactory;

/** Compromise state for the computers owned by one rank. */
final class PartitionState {
    private final ChainPartition.Partition partition;
    private final int isolated;
    private final int protectedComputer;
    private int[] current;
    private int[] next;
    private boolean changed;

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

    void boundaryState(int[] outgoing, int offset) {
        if (current.length > 0) {
            outgoing[offset] = activeAt(0);
            outgoing[offset + 1] = activeAt(current.length - 1);
        }
    }

    void prepareInterior() {
        changed = false;
        for (int index = 1; index < current.length - 1; index++) {
            update(index, activeAt(index - 1), activeAt(index + 1));
        }
    }

    boolean finishStep(int leftActive, int rightActive) {
        int last = current.length - 1;
        if (last >= 0) {
            update(0, leftActive, last == 0 ? rightActive : activeAt(1));
        }
        if (last > 0) {
            update(last, activeAt(last - 1), rightActive);
        }
        int[] previous = current;
        current = next;
        next = previous;
        return changed;
    }

    private void update(int index, int left, int right) {
        int computer = partition.computerId(index);
        boolean canCompromise = computer != isolated && computer != protectedComputer;
        next[index] = current[index] == 1 || (canCompromise && (left == 1 || right == 1)) ? 1 : 0;
        changed |= next[index] != current[index];
    }

    int[] snapshot() {
        return current.clone();
    }

    void restore(int[] verifiedGlobalState) {
        System.arraycopy(verifiedGlobalState, partition.firstComputer() - 1, current, 0, current.length);
    }
}
