# Two-Laptop Socket Execution

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Contributions

- Sultan Majeed: configurable socket workers, coordinator implementation,
  and worker hosting.
- Muhammad Hamza Naseer: coordinator execution on the second laptop
  during the joint test.

## Purpose

Verify that the coordinator can send simulation tasks across the local
network to workers running on another physical laptop.

## Test Setup

| Component | Location |
| --- | --- |
| Coordinator | Hamza's laptop |
| Three worker processes | Sultan's laptop |
| Worker Wi-Fi address during test | 192.168.10.7 |
| Worker ports | 5001, 5002, 5003 |
| Computers per simulation | 100 |
| Steps per simulation | 99 |
| Topology | Chain |

Hamza used a separate detached Git worktree containing Sultan's branch.
This allowed testing without changing Hamza's development branch.

The worker address is specific to this test and may change.

## Worker Commands

Run each command in a separate terminal on Sultan's laptop,
from D:\CyberShield:

    java -cp out cybershield.WorkerServer 192.168.10.7 5001

    java -cp out cybershield.WorkerServer 192.168.10.7 5002

    java -cp out cybershield.WorkerServer 192.168.10.7 5003

Start all three workers before running the coordinator.

## Coordinator Command

Run on Hamza's laptop from D:\CyberShield-LAN-Test:

    java -cp out cybershield.MultiWorkerCoordinator 192.168.10.7 5001 192.168.10.7 5002 192.168.10.7 5003

## Verified Results

| Scenario | Endpoint | Local total | Worker total | Match |
| --- | --- | ---: | ---: | --- |
| No defence | 192.168.10.7:5001 | 100 | 100 | YES |
| Isolate Computer 1 | 192.168.10.7:5002 | 1 | 1 | YES |
| Protect Computer 51 | 192.168.10.7:5003 | 50 | 50 | YES |

The coordinator reported that all three worker totals matched local
execution. Three independent connections were dispatched concurrently.

Observed coordinator exit code: 0.

## Interpretation

Simulation tasks were executed on a different laptop from the coordinator.

Each worker processed a complete independent scenario.
The test did not divide one network simulation across multiple laptops.

The worker processes all ran on Sultan's laptop; they were not three
separate physical worker machines.

## Limitations

- Verification compares final compromised totals, not every computer state.
- No distributed timing or speedup was measured.
- This is Java TCP socket execution, not an MPJ cluster-mode test.
- Workers accept one coordinator connection per execution and then exit.
- Restart all three workers before repeating the complete test.
- Cross-laptop failure recovery has not been verified by this successful run.