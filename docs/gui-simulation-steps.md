# GUI Single-Step Simulation

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Muhammad Hamza Naseer — background single-step execution,
state-table updates, and simulation progress display.

## Purpose

The Next step button advances an initialized network by one
simulation step.

This allows users to observe compromise propagation and the
effect of isolation or protection.

## Usage

1. Select a topology, computer count, and defence.
2. Click Initialize network.
3. Click Next step to advance the simulation.
4. Inspect the computer states, summary, and status line.
5. Click Reset to clear the network.

Changing configuration controls does not change the active network.
Click Initialize network to apply the new selections.

## Step Behavior

Each click calls SequentialSimulator.runStep once.

The simulator first determines new compromises from the states
at the beginning of the step, then applies those changes.

A newly compromised computer cannot spread compromise further
during that same step.

After successful completion, the GUI:

- Increments the step counter.
- Refreshes all displayed computer states.
- Updates compromised and healthy totals.
- Shows the number of newly compromised computers.

## Background Execution

Simulation work runs in a SwingWorker background task.

Controls are disabled while initialization or a simulation step
is running, preventing overlapping GUI operations.

The table and labels are refreshed on Swing's event thread after
the background task completes.

This background execution keeps simulation work away from the
event thread. It does not make the propagation algorithm parallel:
this version uses SequentialSimulator.

## No Further Spread

If a step produces zero new compromises, the status line reports:

```text
No further spread with current settings
```

For the current deterministic model, with unchanged connections
and defence settings, subsequent steps cannot introduce new
compromises once this state is reached.

The Next step button remains available. Further clicks advance
the step counter even if the network states remain unchanged.

## Reset and Reinitialization

Reset clears the network, simulator, table, and step counter.
It disables Next step until another network is initialized.

Reinitialization creates a fresh network and starts at Step 0.

## Error Handling

If a background step fails, the GUI reports the error and disables
further stepping until a fresh network is initialized.

This version does not provide rollback of a failed step.

## Compile and Launch

```powershell
javac -d out src\cybershield\*.java
```

After compilation succeeds:

```powershell
java -cp out cybershield.CyberShieldGUI
```

## Verified Protection Result

The supplied execution screenshot shows:

| Setting | Observed value |
|---|---|
| Topology | Chain |
| Computers | 7 |
| Defence | Protect middle |
| Protected computer | Computer 4 |
| Completed step | 3 |
| Compromised computers | 1, 2, 3 |
| Healthy computers | 4, 5, 6, 7 |
| Newly compromised at Step 3 | 0 |

The summary reports three compromised and four healthy computers.

Computer 4 remains healthy and protected, blocking propagation
to the remaining computers.

## Additional Manual Checks

The following expected results provide a verification checklist.
They are not established by the protection screenshot alone.

| Configuration and action | Expected result |
|---|---|
| Seven-node chain, no defence, Step 1 | Computers 1 and 2 compromised |
| Same network, Step 2 | Computers 1, 2, and 3 compromised |
| Fresh network, isolate source, Step 1 | Only Computer 1 compromised |
| Reset | Empty table and disabled Next step button |

## Current Limitations

- Steps are advanced manually.
- Continuous Run and Pause controls are not implemented.
- The GUI uses sequential simulation only.
- No GUI timing or speedup measurements are provided.
- Computer states are displayed in a table rather than a network diagram.

## Related Documentation

- [GUI initialization](gui-initialization.md)
## Single-Step Protection Screenshot

![GUI showing propagation blocked by protected Computer 4 at Step 3](screenshots/gui-step-protection.png)

Figure 1: In a seven-computer chain, Computers 1 through 3 are
compromised while protected Computer 4 remains healthy.
At Step 3, no new computers become compromised. The summary
shows three compromised and four healthy computers.
