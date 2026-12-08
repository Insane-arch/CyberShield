package cybershield;

import java.io.DataOutput;
import java.io.IOException;

/** The verified session ID and final compromised count returned for one task. */
record WorkerResponse(int taskId, int compromisedCount) {
    void writeTo(DataOutput output) throws IOException {
        output.writeInt(taskId);
        output.writeInt(compromisedCount);
    }
}
