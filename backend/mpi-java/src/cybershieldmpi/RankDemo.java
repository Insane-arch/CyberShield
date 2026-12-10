package cybershieldmpi;

import mpi.MPI;

import java.net.InetAddress;
import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.util.Collections;
import java.util.TreeSet;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class RankDemo {

    private static String hostname() {
        String computer = System.getenv("COMPUTERNAME");

        if (computer != null && !computer.isBlank()) {
            return computer.trim().replaceAll("\\s+", "_");
        }

        try {
            return InetAddress.getLocalHost()
                    .getHostName()
                    .replaceAll("\\s+", "_");
        } catch (Exception failure) {
            return "unknown";
        }
    }

    private static String networkAddresses() {
        TreeSet<String> addresses = new TreeSet<>();

        try {
            var interfaces =
                    NetworkInterface.getNetworkInterfaces();

            if (interfaces == null) {
                return "unavailable";
            }

            for (NetworkInterface adapter :
                    Collections.list(interfaces)) {

                if (!adapter.isUp() || adapter.isLoopback()) {
                    continue;
                }

                for (InetAddress address :
                        Collections.list(adapter.getInetAddresses())) {

                    if (address instanceof Inet4Address
                            && !address.isLoopbackAddress()
                            && !address.isLinkLocalAddress()) {

                        addresses.add(address.getHostAddress());
                    }
                }
            }
        } catch (Exception failure) {
            return "unavailable";
        }

        return addresses.isEmpty()
                ? "none"
                : String.join(",", addresses);
    }

    public static void main(String[] args) throws Exception {
        MPI.Init(args);

        try {
            int rank = MPI.COMM_WORLD.Rank();
            int size = MPI.COMM_WORLD.Size();

            if (rank == 0) {
                System.out.println(
                        "CyberShield - MPJ Rank Demonstration");

                System.out.println(
                        "Muhammad Hamza Naseer - 247121");

                System.out.println(
                        "Sultan Majeed - 247187");

                System.out.println("Total ranks: " + size);
            }

            MPI.COMM_WORLD.Barrier();

            // Preserve the original output contract.
            System.out.println(
                    "Hello from rank " + rank + " of " + size);

            String host = hostname();
            long pid = ProcessHandle.current().pid();
            String addresses = networkAddresses();

            System.out.printf(
                    "CS_MPI_RANK_HOST_V1 rank=%d size=%d "
                    + "host=%s pid=%d ipv4=%s%n",
                    rank,
                    size,
                    host,
                    pid,
                    addresses
            );

            MPI.COMM_WORLD.Barrier();

            if (rank == 0) {
                System.out.println(
                        "Rank placement diagnostics completed.");

                System.out.println(
                        "Compare host and IPv4 fields to verify "
                        + "physical machine placement.");
            }

        } finally {
            MPI.Finalize();
        }
    }
}