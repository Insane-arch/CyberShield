package cybershieldmpi;

import cybershield.Network;
import cybershield.NetworkFactory;
import cybershield.SequentialSimulator;

/** Independent chain reference that can be advanced and checked at any completed step. */
final class SequentialStepReference {
    private final Network network;
    private final SequentialSimulator simulator;
    private int completedSteps;

    SequentialStepReference(int computers, int scenario) {
        network = NetworkFactory.createChainScenario(computers, scenario);
        simulator = new SequentialSimulator(network);
    }

    void advanceTo(int step) {
        if (step < completedSteps) {
            throw new IllegalArgumentException("The sequential reference cannot move backwards.");
        }
        while (completedSteps < step) {
            simulator.runStep();
            completedSteps++;
        }
    }

    int expectedState(int computerId) {
        return network.getComputer(computerId).isCompromised() ? 1 : 0;
    }

    int firstMismatch(int[] state) {
        if (state.length != network.getSize()) {
            throw new IllegalArgumentException("The reference requires one state per computer.");
        }
        for (int index = 0; index < state.length; index++) {
            if (state[index] != expectedState(index + 1)) {
                return index + 1;
            }
        }
        return 0;
    }

    int compromisedCount() {
        return simulator.getCompromisedCount();
    }
}
