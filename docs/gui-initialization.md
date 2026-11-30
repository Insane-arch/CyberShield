# CyberShield GUI: Network Initialization

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Muhammad Hamza Naseer — Swing interface, network initialization,
computer-state display, and reset controls.

## Purpose

The interface allows users to configure and initialize a simulated
network without entering configuration commands in a terminal.

This version displays initial computer states. It does not yet
advance the simulation.

## Available Controls

| Control | Purpose |
|---|---|
| Topology | Select Chain, Ring, or Star |
| Computers | Choose between 3 and 1000 computers |
| Defence | Select No defence, Isolate source, or Protect middle |
| Initialize network | Create a fresh network with the selected settings |
| Reset | Clear the active network and displayed states |

Changing a selection does not modify the displayed network until
Initialize network is clicked.

Reset retains the selected configuration values.

## State Display

The table displays each computer's:

- ID
- Healthy or compromised state
- Isolation flag
- Protection flag

Table cells cannot be edited directly.

The summary displays the total computer count, compromised count,
and healthy count.

The status line identifies the initialized topology, defence, and
simulation step.

## Initialization Rules

Computer 1 starts compromised.

- No defence leaves all isolation and protection flags unset.
- Isolate source isolates Computer 1.
- Protect middle protects Computer size / 2 + 1.

Division uses integer division. With seven computers, the
protection target is Computer 4.

Every initialization creates a fresh Network object.

## Interface Responsiveness

Network construction runs in a SwingWorker background task.

Configuration controls are disabled while initialization is in
progress. The table and labels are updated on Swing's event thread
when the background task completes.

## Compile and Launch

Run from the project directory in PowerShell:

```powershell
javac -d out src\cybershield\*.java
```

After successful compilation:

```powershell
java -cp out cybershield.CyberShieldGUI
```

## Verified Checks

The following checks used a seven-computer chain.

| Check | Verified result |
|---|---|
| Initial launch | Empty table; no network initialized |
| No-defence initialization | Computer 1 compromised; six computers healthy |
| Source isolation | Computer 1 marked isolated |
| Middle protection | Computer 4 marked protected |
| Reset | Table cleared and Reset button disabled |

The no-defence screenshot shows seven rows, one compromised
computer, six healthy computers, and Step 0.

The isolation, protection, and reset checks were reported as
completed by the implementer.

## Current Limitations

- Computer states are shown in a table, not a network diagram.
- Step and Run controls are not yet implemented.
- Execution-mode selection is not yet implemented.
- GUI history export is not yet implemented.
- Socket, MPJ, and CUDA execution are not connected to this interface.
- Ring and Star are available choices but were not covered by
  the GUI checks recorded on this page.
## Initialized Network Screenshot

![CyberShield GUI displaying a seven-computer chain at step zero](screenshots/gui-chain-initialization.png)

Figure 1: The GUI initializes a seven-computer chain without defence.
Computer 1 is compromised, Computers 2 through 7 are healthy, and
the summary shows one compromised and six healthy computers at Step 0.
