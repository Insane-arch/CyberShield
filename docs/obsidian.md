# CyberShield Obsidian 1.1

The desktop changes build on the integrated GUI at f79cdd9. The previous 21 desktop commits were already present. The branch for this work is `hamza-gui-upgrade`. The simulator algorithms, CUDA kernels and collaborator backend sources are unchanged.

## Build and launch

Run these commands in PowerShell with the JDK on PATH. The launcher selects the newest desktop build. CUDA executables, compiled backend classes and MPJ are needed for their respective workloads.

```powershell
Set-Location D:\pdc-lab-project
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-desktop.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/run-desktop.ps1
```

[Controls and shortcuts](premium-desktop.md) · [Obsidian screenshot](obsidian-network.png) · [Porcelain screenshot](porcelain-network.png)

## Version 1.1

F11 and the menu bar control toggle borderless fullscreen. The same Swing frame and workspaces survive the native window decoration change. Escape restores the window when the main frame has focus. The layout reserves space for distributed output and automatically compacts the sidebar in narrow windows. Chart labels, nested borders, menus and tooltips follow the current appearance. Table headings align with their values and dropdowns allow space for the focus ring.

| Change | Commit |
| --- | --- |
| Fullscreen and restoration during execution | f38fedf |
| Responsive sidebar and distributed configuration | a049043 |
| Porcelain contrast and live palette updates | f2973af |
| High-DPI selectors and table headings | b80c2dd |
| Modal keyboard and toolbar tests | f3c3f70 |

[CPU benchmark](porcelain-cpu.png) · [Native CUDA performance](porcelain-cuda.png) · [Managed TCP results](obsidian-tcp.png)

The screenshots show individual verification runs. Measured durations vary by machine and workload.

## Original implementation tracker

| Area | Delivered | Commit |
| --- | --- | --- |
| Appearance | Shared palettes, tables, typography and charts across six workspaces | 2f016ca |
| Network and CPU | Snapshot neighbor inspection, state proportions, progress and elapsed time | a513428 |
| Distributed and overview | Local readiness, MPJ runtime override, TCP defaults, adapter refresh and cancellation guidance | 2619762 |
| Comparison and history | Measured timing by scope, comparable saved runs, filters, lazy result rows and report preview | 14f3c85 |
| Shell, settings and help | Live theme changes, simulation controls, dismissible feedback and updated guidance | 06d1e3e |
| CUDA, distributed and comparison | Bounded visible logs, startup guidance and CPU export feedback | 456a573 |

## Verification

- Fresh desktop compilation passed. The PowerShell launcher opened a responsive CyberShield window.
- DesktopAppearanceChecks and DesktopNetworkChecks passed. DesktopShellChecks passed with standard and reduced motion. Coverage includes theme switching with retained workspace and input state, table contrast and transcript bounds.
- All 21 checks in the native application run passed, including CPU scheduling and execution, history and reporting, comparison, local TCP and MPJ integration, native CUDA on an RTX 3060 Laptop GPU, cancellation, restart and benchmark CSV validation. This run used existing compiled backend classes.

```powershell
$env:MPJ_HOME = 'D:\mpj-v0_44\mpj-v0_44'
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-cuda-application.ps1 -Native -CollaboratorClasses ./backend/out -Mpi
```

- The visual check opened all six workspaces in both themes at requested frame sizes of 1280×720, 1600×900 and 1920×1080, plus maximized and borderless fullscreen. It also exercised overview, settings, guide, network configuration, report options and MPI validation. The linked screenshots capture the Swing content after one simulation step using temporary history.
- DesktopFullscreenChecks exercised all six workspaces, a running simulation, live theme changes, Escape with and without a modal dialog, menu bar control, a single displayable application frame, and restoration from normal and maximized states.
- DesktopShellChecks also passed with Java UI scale overrides of 1 and 1.5. The minimum 950×650 window and all three requested frame sizes were checked for network headings and distributed output.
- A separate Swing action run saved 33 CPU simulation rows, 80 CPU benchmark rows, four native CUDA scenarios, three loopback TCP results, 12 local MPI tasks and four comparison modes. The run switched fullscreen and theme immediately after starting CPU benchmarking, TCP and MPI. All six results reached temporary history.

To repeat the visual regression checks after building, run each check with the desktop available and allow the test window to take focus.

```powershell
$classes = (Get-ChildItem out -Directory -Filter 'desktop-*' | Sort-Object LastWriteTime -Descending | Select-Object -First 1).FullName
java -cp $classes cybershield.DesktopAppearanceChecks
java -cp $classes cybershield.DesktopShellChecks
java -cp $classes cybershield.DesktopFullscreenChecks
```

## Scope and limitations

Windows was tested at 125% scaling on a single 1920×1080 display. Java scale overrides do not exercise Windows monitor changes. Larger requested frames may exceed the physical screen. Component captures exclude native window borders. Physical multi-host TCP, MPI and remote cancellation remain unverified. The overview and settings remain dialogs. Theme selection is explicit. CUDA binaries still follow the build scripts' output paths. The overview reports available local information and does not infer remote availability or GPU utilization.
