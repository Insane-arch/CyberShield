package cybershieldmpi;

import java.util.Locale;
import mpi.MPI;

/** Reports the measurement capabilities used by the local multicore launcher. */
public final class MpiRuntimeCapabilities {
    private MpiRuntimeCapabilities() {}

    public static void main(String[] args) throws Exception {
        MPI.Init(args);
        try {
            double tick = MPI.Wtick();
            if (MPI.COMM_WORLD.Rank() == 0) {
                System.out.printf(Locale.ROOT, "MPI CAPABILITIES PASS: ranks=%d mpi_clock_tick_raw=%s "
                        + "measurement_clock=System.nanoTime "
                        + "application_calls=true logical_elements=true request_completion=true "
                        + "runtime_collective_messages=unavailable runtime_transport_bytes=unavailable%n",
                        MPI.COMM_WORLD.Size(), Double.toString(tick));
            }
        } finally {
            MPI.Finalize();
        }
    }
}
