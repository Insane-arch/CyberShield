# CyberShield desktop interface

The sidebar opens the network simulation, CUDA, CPU, distributed, performance comparison, and history workspaces. Use Tab to reach the workspace selector and the arrow keys to change workspaces. Nested result tabs group each workspace’s outputs.

| Shortcut | Action |
| --- | --- |
| F1 | Open the interactive test guide |
| Ctrl+Shift+N | Open shared network configuration |
| F11 | Enter or exit fullscreen |
| Ctrl+, | Open desktop settings |
| Ctrl+B | Expand or collapse the sidebar |
| Alt+1 through Alt+6 | Open a workspace directly |

Use **Reduce motion** in **View → Settings** to suppress decorative transitions and propagation pulses. The JVM option `-Dcybershield.reduceMotion=true` starts the application with reduced motion.

The network diagram displays a copied simulation snapshot. A pulse marks a newly compromised node. Protective and isolation rings distinguish containment states, and dashed links mark blocked connections. Hover over or select a node to inspect its state. Tab to the diagram and use Left and Right to inspect computers by ID. Use + and − to zoom, drag to pan, or choose **Fit** to restore the default view. The simulation footer shows the completed step and offers playback speed controls for automatic step scheduling. For networks above 40 computers, use the state table.

**Application overview** displays the local processor count, Java version, CUDA build and device probe, compiled distributed classes, MPJ runtime libraries, and the five most recent saved runs. Use **Refresh** after building components or updating history. Verify GPU execution and remote connectivity through the relevant workspace tests. Desktop TCP backend discovery checks the integrated `backend/out` first and retains the previous fallbacks.

![Network simulation workspace at launch](premium-desktop-baseline.png)

The screenshot shows the initial desktop upgrade running on Windows with 125% display scaling.

Choose **Dark theme on next launch** in **View → Settings** to save the theme preference. Reopen CyberShield to apply the selected palette to all workspaces. **Reduce motion** takes effect immediately and is remembered between launches.

The CPU workspace separates workload, execution mode and benchmark inputs. Results retain final state, step history, per-mode timing, scheduling views and CSV export. CUDA shows the selected launch geometry and verified scenario count. Check **GPU information** for live diagnostics and **Help → Test guide** for build commands.

The distributed workspace identifies managed loopback TCP, configured TCP, local MPI, and physical MPI executions. Hover over the execution mode to see configured worker endpoints or the selected machines file. **Update network** refreshes local adapters while keeping the selected IP if it is still active. A saved profile lists configured endpoints before any connection check. Run output shows execution errors and any required follow-up after cancelling a physical MPI run.

Performance charts display measured time in its recorded scope. Computation, CUDA including transfers, and subprocess wall time have separate views. Speedup divides the matching sequential time by the selected mode's time. Efficiency divides speedup by recorded parallelism where available. Missing ratios are marked **Unavailable**, and distributed allocation bars show each observed executor's share of verified tasks.

**View → Settings** can save a default compiled backend directory. A missing or invalid saved directory falls back to automatic discovery. **Restore defaults** stages the default appearance, motion, and backend settings. Choose **Save settings** to apply them. The full shortcut reference is under **Help → Keyboard shortcuts**.

The status bar briefly reports saved runs and execution or configuration errors while you work. Use each workspace's results and output to inspect the full details.

In **History and reports**, filter by workspace or search saved metadata, then select a row to see the execution mode, result count and details. Use **Clear filters** to return to all runs. **Export CSV** preserves the recorded data and **Save report** generates the selected presentation format.
