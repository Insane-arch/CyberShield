# GUI Run and Pause Controls

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Muhammad Hamza Naseer — GUI execution controls and background simulation.

## Purpose

The interface lets the user watch the simulated attack spread automatically,
pause the simulation, and resume from its current state.

These controls use the existing sequential simulation engine.

## Controls

| Control | Behaviour |
| --- | --- |
| Initialize network | Creates a fresh network using the selected settings. |
| Next step | Executes one simulation step while automatic execution is stopped. |
| Run | Starts or resumes automatic execution. |
| Pause | Stops scheduling further automatic steps. |
| Reset | Clears the current network and displayed results while idle. |

## Automatic Execution

A Swing timer schedules the next simulation step after a viewing delay
of approximately 400 milliseconds.

Each step runs in a background SwingWorker. After that step finishes,
the interface updates the table and summary.

If automatic execution remains active, the timer schedules another step.

The delay is for viewing the simulation. It is not a performance measurement
or a guarantee that each step takes exactly 400 milliseconds.

## Pause and Resume

Pause stops the timer and prevents additional automatic steps from starting.

If a simulation step is already running, that step finishes before the
interface becomes fully paused.

Pressing Run again continues with the existing network and step count.
It does not initialize a new network.

The timer listener checks whether automatic execution is still active
before starting a step. This prevents an already queued timer event from
starting another step after Pause.

## Automatic Stopping

When a completed step produces zero newly compromised computers, automatic
execution stops.

The interface displays:

Stopped: no further spread

Next step, Run, and Pause become disabled for that stable simulation.
Initialize network and Reset remain available.

This stopping rule assumes that the connections and defence settings
remain unchanged.

## Background Execution

Simulation work runs in a SwingWorker so that the interface can remain
responsive.

The table is refreshed after the background step completes.

Configuration controls are disabled during automatic execution and while
a step is running.

Using a background worker keeps the interface responsive; it does not
make the simulation algorithm parallel.

## Verified Example

Configuration:

- Topology: Chain
- Computers: 7
- Defence: No defence
- Initially compromised: Computer 1

### Paused State

The observed paused run showed:

- Step: 5
- Compromised computers: 6
- Healthy computers: 1
- Computers 1 through 6 compromised
- Computer 7 healthy
- Status: Paused
- Run available and Pause disabled

### Completed State

The observed completed run showed:

- Step: 7
- Compromised computers: 7
- Healthy computers: 0
- Newly compromised in the final step: 0
- Status: Stopped: no further spread
- Next step, Run, and Pause disabled

Computer 7 becomes compromised at step 6. Step 7 makes no further changes
and detects that the simulation is stable.

## Build and Launch

Run these commands from the repository root:

```powershell
New-Item -ItemType Directory -Force -Path out | Out-Null
javac -d out src\cybershield\*.java
java -cp out cybershield.CyberShieldGUI
## Paused Execution Screenshot

![CyberShield paused at step 5](screenshots/gui-run-paused.png)

Figure 1: The seven-computer chain is paused at step 5. Computers 1 through
6 are compromised, while Computer 7 remains healthy. Run is available
to resume execution, and Pause is disabled.

## Completed Execution Screenshot

![CyberShield automatically stopped at step 7](screenshots/gui-run-completed.png)

Figure 2: All seven computers are compromised. Step 7 produces zero newly
compromised computers, so automatic execution stops. Next step, Run,
and Pause are disabled, while Initialize network and Reset remain available.

The final computer became compromised at step 6. Step 7 confirms that
no further spread occurs.

## Pooled Execution - 40 Computer Chain

![Pooled execution for a 40-computer chain](screenshots/gui-pooled-chain-40.png)

Figure: CyberShield GUI showing reusable worker pool execution
with a 40-computer chain network topology.

