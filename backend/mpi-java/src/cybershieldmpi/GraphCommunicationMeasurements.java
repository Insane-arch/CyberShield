package cybershieldmpi;

import java.util.OptionalLong;

/** Application measurements and optional observations from the MPI runtime. */
record GraphCommunicationMeasurements(long logicalWords, OptionalLong runtimeTransportBytes,
        OptionalLong runtimeCollectiveMessages) {
    GraphCommunicationMeasurements {
        if (logicalWords < 0 || runtimeTransportBytes.orElse(0) < 0 || runtimeCollectiveMessages.orElse(0) < 0) {
            throw new IllegalArgumentException("Communication measurements must be nonnegative.");
        }
    }

    static GraphCommunicationMeasurements localMulticore(long logicalWords) {
        return new GraphCommunicationMeasurements(logicalWords, OptionalLong.empty(), OptionalLong.empty());
    }

    String report() {
        return "MPI APPLICATION PROFILE: logical_words=" + logicalWords + " runtime_transport_bytes="
                + field(runtimeTransportBytes) + " runtime_collective_messages=" + field(runtimeCollectiveMessages);
    }

    private static String field(OptionalLong sample) {
        return sample.isPresent() ? Long.toString(sample.getAsLong()) : "unavailable";
    }
}
