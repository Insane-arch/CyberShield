# CyberShield desktop interface

The sidebar opens the network simulation, CUDA, CPU, distributed, performance comparison, and history workspaces. Use Tab to reach the workspace selector and the arrow keys to change workspaces. Nested result tabs group each workspace’s outputs.

| Shortcut | Action |
| --- | --- |
| F1 | Open the interactive test guide |
| Ctrl+Shift+N | Open shared network configuration |
| F11 | Toggle borderless fullscreen on the current display |
| Escape | Leave fullscreen when the main window has focus |
| Ctrl+, | Open desktop settings |
| Ctrl+B | Expand or collapse the sidebar |
| Alt+1 through Alt+6 | Open a workspace directly |

The button at the right of the menu bar also toggles fullscreen. F11 restores the previous size, position and maximized state. Modal dialogs handle their own Escape key. **View → Maximize / restore** keeps the Windows title bar and is available in windowed mode.

Below 1,140 logical pixels of workspace width the sidebar automatically shows icons. Widen the window to return to your saved sidebar preference. Hover over an icon to see its name and keyboard shortcut.

Use **Reduce motion** in **View → Settings** to suppress decorative transitions and propagation pulses. The JVM option `-Dcybershield.reduceMotion=true` starts the application with reduced motion.

The network diagram displays a copied simulation snapshot. A pulse marks a newly compromised node. Protective and isolation rings distinguish containment states, and dashed links mark blocked connections. Hover over or select a node to inspect its state. Tab to the diagram and use Left and Right to inspect computers by ID. Use + and − to zoom, drag to pan, or choose **Fit** to restore the default view. The simulation footer shows the completed step and offers playback speed controls for automatic step scheduling. For networks above 40 computers, use the state table.

**Application overview** displays the local processor count, Java version, CUDA build and device probe, compiled distributed classes, MPJ runtime libraries, and the five most recent saved runs. Use **Refresh** after building components or updating history. Verify GPU execution and remote connectivity through the relevant workspace tests. Desktop TCP backend discovery checks the integrated `backend/out` first and retains the previous fallbacks.

### Appearance

Obsidian is the default for a new profile. Existing preferences are respected. Press **Ctrl+,**, select **Obsidian** or **Porcelain**, then choose **Save settings**. The palette changes immediately without rebuilding the simulation. **Reduce motion** is also remembered.

![Obsidian after one step on a seven-computer chain](obsidian-network.png)

![Porcelain after one step on the same topology](porcelain-network.png)

The diagram shows healthy and compromised proportions. Select a computer to inspect its neighbors. The CPU workspace shows elapsed time after execution.

The CPU workspace separates workload, execution mode and benchmark inputs. Results retain final state, step history, per-mode timing, scheduling views and CSV export. CUDA shows the selected launch geometry and verified scenario count. Check **GPU information** for live diagnostics and **Help → Test guide** for build commands.

The distributed workspace identifies managed loopback TCP, configured TCP, local MPI, and physical MPI executions. Hover over the execution mode to see configured worker endpoints or the selected machines file. **Update network** refreshes local adapters while keeping the selected IP if it is still active. A saved profile lists configured endpoints before any connection check. Run output shows execution errors and any required follow-up after cancelling a physical MPI run.

Performance charts display measured time in its recorded scope. Computation, CUDA including transfers, and subprocess wall time have separate views. Speedup divides the matching sequential time by the selected mode's time. Efficiency divides speedup by recorded parallelism where available. Missing ratios are marked **Unavailable**, and distributed allocation bars show each observed executor's share of verified tasks.

### Execution settings and feedback

In **View → Settings**, choose the compiled backend directory and MPJ Express installation, or leave them blank for automatic backend discovery and the MPJ_HOME environment variable. Set TCP connect and read timeouts in milliseconds. Restart to use the new startup defaults. **Restore defaults** stages changes until you choose **Save settings**. See **Help → Keyboard shortcuts** for the full shortcut list.

In Distributed, use **Show configuration** to reopen the controls after starting a run. Readiness checks describe local prerequisites. Run a batch against authorized endpoints to verify connectivity. After cancelling a physical job, check the remote workers independently.

In windowed mode, press **Escape** to dismiss a transient status message. The CUDA, distributed and comparison transcripts retain up to 131,072 characters and mark omitted output. Verification and exports use the full results.

### History and reports

Filter by workspace, execution mode, verification and local date or search saved metadata. Use **Clear filters** to reset. Select a benchmark under **Result rows**, then open **Timing trend** to see up to ten recent verified measurements with matching settings and timing scope. A trend needs two comparable runs.

**Preview** shows plain text and summarizes runs over 1,000 rows. Long previews may be shortened. **Export CSV** preserves recorded data. Choose **Save report** for plain text or Markdown and enable result rows for the full table.

See the [Obsidian release notes](obsidian.md) for build steps, verification and limitations.
