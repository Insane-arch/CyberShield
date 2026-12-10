# Java MPJ Express Setup and Rank Demonstration

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — MPJ Express setup and Java rank demonstration.

## Purpose

This demonstration verifies that CyberShield can run a Java
message-passing program using MPJ Express.

MPJ Express implements the mpiJava API. This first demonstration
uses its local multicore configuration.

## Verified Environment

| Component | Value |
|---|---|
| Operating system | Windows |
| Java compiler | javac 25.0.4.1 |
| Java runtime | Microsoft OpenJDK 25.0.4.1 |
| MPJ Express | 0.44 |
| MPJ installation | D:\Tools\mpj-v0_44 |
| Execution mode | multicore |
| Number of ranks | 4 |

The rank demonstration compiled and ran successfully in this
environment. This result does not establish compatibility for
every MPJ feature or execution mode.

## Source and Output Locations

Source:

```text
mpi-java/src/cybershieldmpi/RankDemo.java
```

Compiled classes:

```text
out/mpi
```

MPJ sources are separate from the main Java source directory
because they require the external MPJ library when compiling.

The MPJ distribution is installed outside the Git repository.

## Download

MPJ Express release files:

https://sourceforge.net/projects/mpjexpress/files/releases/

The demonstrated installation uses mpj-v0_44.zip.

Extract the distribution and identify the folder containing
lib/mpj.jar and lib/starter.jar.

## Configure the Current Terminal

Run in PowerShell:

```powershell
Set-Location D:\CyberShield
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"
```

This assignment applies to the current PowerShell session and
programs launched from it. Repeat it in a new terminal.

## Compile

```powershell
New-Item -ItemType Directory -Force -Path out\mpi | Out-Null

javac -cp "$env:MPJ_HOME\lib\mpj.jar" -d out\mpi mpi-java\src\cybershieldmpi\RankDemo.java
```

The compile classpath supplies MPJ's mpi package.

## Run

```powershell
java -jar "$env:MPJ_HOME\lib\starter.jar" -np 4 -dev multicore -cp out\mpi cybershieldmpi.RankDemo
```

| Argument | Meaning |
|---|---|
| -np 4 | Start four ranks |
| -dev multicore | Use local multicore mode |
| -cp out\mpi | Locate compiled application classes |
| cybershieldmpi.RankDemo | Fully qualified application class |

## Program Behavior

1. MPI.Init initializes the message-passing environment.
2. Rank returns the calling participant's identifier.
3. Size returns the number of participants in COMM_WORLD.
4. Rank 0 prints the project header and total rank count.
5. Barrier waits until every rank reaches the synchronization point.
6. Each rank prints its identifier.
7. MPI.Finalize completes the message-passing execution.

The barrier does not impose an order on the messages printed
after it.

## Observed Output

```text
MPJ Express (0.44) is started in the multicore configuration
CyberShield - MPJ Rank Demonstration
Muhammad Hamza Naseer - 247121
Sultan Majeed - 247187
Total ranks: 4
Hello from rank 0 of 4
Hello from rank 1 of 4
Hello from rank 2 of 4
Hello from rank 3 of 4
```

All four ranks appeared in the observed run. Their message order
may differ in later executions.

## Scope and Limitations

This verifies initialization, rank identification, communicator size,
barrier synchronization, and finalization.

MPJ multicore mode represents ranks using threads within a local
JVM. Four ranks here do not mean four physical computers or four
separate operating-system processes.

This demonstration does not yet distribute CyberShield simulation
tasks, exchange task results, or measure performance.

Cluster-mode execution requires separate configuration and has
not been verified.
## Rank Demonstration Screenshot

![MPJ Express running four Java ranks in multicore mode](screenshots/mpj-four-rank-demo.png)

Figure 1: MPJ Express 0.44 runs RankDemo with four ranks.
Each rank reports its identifier and communicator size.
This execution uses local multicore mode on one computer.
