# CyberShield desktop interface

The sidebar opens the network simulation, CUDA, CPU, distributed, performance comparison, and history workspaces. Use Tab to reach the workspace selector and the arrow keys to change workspaces. Nested result tabs group each workspace’s outputs.

| Shortcut | Action |
| --- | --- |
| F1 | Open the interactive test guide |
| Ctrl+Shift+N | Open shared network configuration |
| F11 | Enter or exit fullscreen |
| Ctrl+B | Expand or collapse the sidebar |
| Alt+1 through Alt+6 | Open a workspace directly |

Use **View → Reduce motion** to suppress decorative transitions and propagation pulses. The JVM option `-Dcybershield.reduceMotion=true` starts the application with reduced motion.

The network diagram displays a copied simulation snapshot. A pulse marks a newly compromised node. Protective and isolation rings distinguish containment states, and dashed links mark blocked connections. Hover over or select a node to inspect its state. Tab to the diagram and use Left and Right to inspect computers by ID. Use + and ? to zoom, drag to pan, or choose **Fit** to restore the default view. The simulation footer shows the completed step and offers playback speed controls for automatic step scheduling. For networks above 40 computers, use the state table.

**Application overview** displays the local processor count, Java version, CUDA build and device probe, compiled distributed classes, MPJ runtime libraries, and the five most recent saved runs. Use **Refresh** after building components or updating history. Verify GPU execution and remote connectivity through the relevant workspace tests. Desktop TCP backend discovery checks the integrated `backend/out` first and retains the previous fallbacks.

![Network simulation workspace at launch](premium-desktop-baseline.png)

The screenshot shows the initial desktop upgrade running on Windows with 125% display scaling.

Choose **View ? Dark theme on next launch** to save the theme preference. Reopen CyberShield to apply the selected palette to all workspaces. **Reduce motion** takes effect immediately and is remembered between launches.
