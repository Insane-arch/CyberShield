# CyberShield desktop interface

The sidebar opens the network simulation, CUDA, CPU, distributed, performance comparison, and history workspaces. Use Tab to reach the workspace selector and the arrow keys to change workspaces. Nested result tabs group each workspace’s outputs.

| Shortcut | Action |
| --- | --- |
| F1 | Open the interactive test guide |
| Ctrl+Shift+N | Open shared network configuration |
| F11 | Maximize or restore the application window |

Use **View → Reduce motion** to suppress decorative transitions and propagation pulses. The JVM option `-Dcybershield.reduceMotion=true` starts the application with reduced motion.

The network diagram displays a copied simulation snapshot. A pulse marks a newly compromised node. Protective and isolation rings distinguish containment states, and dashed links mark blocked connections. Hover over a node to inspect its state. For networks above 40 computers, use the state table.

The capability strip checks local dependencies. Verify GPU execution and remote connectivity through the relevant workspace tests. Desktop TCP backend discovery checks the integrated `backend/out` first and retains the previous fallbacks.

![Network simulation workspace at launch](premium-desktop-baseline.png)

The screenshot shows the initial desktop upgrade running on Windows with 125% display scaling.
