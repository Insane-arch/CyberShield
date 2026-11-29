package cybershieldmpi;

import mpi.MPI;

// Project members:
// Muhammad Hamza Naseer - 247121
// Sultan Majeed - 247187

// Implementation: Sultan Majeed
public class RankDemo {

    public static void main(String[] args) throws Exception {
        MPI.Init(args);

        try {
            int rank = MPI.COMM_WORLD.Rank();
            int size = MPI.COMM_WORLD.Size();

            if (rank == 0) {
                System.out.println("CyberShield - MPJ Rank Demonstration");
                System.out.println("Muhammad Hamza Naseer - 247121");
                System.out.println("Sultan Majeed - 247187");
                System.out.println("Total ranks: " + size);
            }

            // All ranks reach this point before printing their messages.
            MPI.COMM_WORLD.Barrier();

            System.out.println(
                    "Hello from rank " + rank + " of " + size);
        } finally {
            MPI.Finalize();
        }
    }
}