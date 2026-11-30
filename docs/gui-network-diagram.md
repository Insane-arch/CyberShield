# GUI Network Diagram

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Muhammad Hamza Naseer — network visualization and GUI integration.

## Purpose

The diagram displays computer states and network connections beside
the state table. It helps explain how network topology and defence
choices affect simulated attack spread.

## Visual Meaning

| Appearance | Meaning |
| --- | --- |
| Green computer | Healthy |
| Red computer | Compromised |
| Number inside a computer | Computer ID |
| P label | Protected computer |
| I label | Isolated computer |
| Solid connection | Connection without an isolated endpoint |
| Dashed connection | Connection blocked by endpoint isolation |

A solid connection does not guarantee successful transmission.
A protected target still rejects compromise.

Isolation blocks communication but does not cure an already
compromised computer.

## Layouts

- Chain: computers follow a sequential path, wrapping for larger networks.
- Ring: computers form a closed loop.
- Star: Computer 1 is the central hub.

Connections are read from the network model.

## Interface Updates

The diagram updates after initialization and each completed simulation step.

Reset clears both the diagram and the state table.

The panel fits the available viewport and recalculates positions when
resized. Very small panels display a request to enlarge the diagram.

## Safe Display Updates

Simulation steps execute in a background SwingWorker.

After a step completes, the Swing event thread copies the computer
states and connections into the diagram component.

Painting reads this snapshot rather than the network being modified
by the simulation.

## Verified Results

All three observed runs used seven computers, with Computer 1
initially compromised.

| Topology | Defence | Compromised | Healthy | Stopping step |
| --- | --- | --- | --- | --- |
| Chain | Protect Computer 4 | 3 | 4 | 3 |
| Ring | Isolate Computer 1 | 1 | 6 | 1 |
| Ring | Protect Computer 4 | 6 | 1 | 4 |

The stopping step is the first executed step that produces zero
newly compromised computers.

### Chain Protection

Computers 1, 2, and 3 become compromised.
Protected Computer 4 blocks the only route to Computers 5, 6, and 7.

### Ring Isolation

Computer 1 remains compromised but cannot spread the attack.
Its two connections are dashed, and all other computers remain healthy.

### Ring Protection

Computer 4 remains healthy, but the attack reaches the other computers
through the two paths from Computer 1.

Protection of one computer therefore produces different containment
results in a chain and a ring.

## Current Limitations

- The diagram displays networks containing up to 40 computers.
- Larger networks remain available in the full state table.
- Dense layouts may require a larger window for readable labels.
- The GUI currently uses sequential simulation.
- Animation is for demonstration, not performance measurement.
- These screenshots do not verify the star layout or every window size.
## Chain Protection Screenshot

![Chain network with Computer 4 protected](screenshots/gui-chain-protection.png)

Figure 1: Computers 1 through 3 are compromised. Computer 4 is protected
and remains healthy, blocking spread to Computers 5 through 7.
The table and diagram agree: three compromised and four healthy.
Step 3 produces zero new compromises and stops the simulation.

## Ring Isolation Screenshot

![Ring network with Computer 1 isolated](screenshots/gui-ring-isolation.png)

Figure 2: Computer 1 remains compromised but is isolated, indicated by
the I label. Its connections to Computers 2 and 7 are dashed because
isolation blocks communication. The other six computers remain healthy.
Step 1 produces zero new compromises and stops the simulation.

## Ring Protection Screenshot

![Ring network with Computer 4 protected](screenshots/gui-ring-protection.png)

Figure 3: Computer 4 remains healthy and carries the P label.
The other six computers become compromised through the two paths
from Computer 1. Step 4 produces zero new compromises and stops
the simulation.

Unlike the chain example, protecting Computer 4 does not prevent
the attack from reaching Computers 5, 6, and 7 through the other
side of the ring.
