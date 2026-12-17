# CyberShield Obsidian release

The desktop changes build on the integrated GUI at f79cdd9. The previous 21 desktop commits were already present. The branch for this work is `hamza-gui-upgrade`. The simulator algorithms, CUDA kernels and collaborator backend sources are unchanged.

## Build and launch

Run these commands in PowerShell with the JDK on PATH. The launcher selects the newest desktop build. CUDA executables, compiled backend classes and MPJ are needed for their respective workloads.

```powershell
Set-Location D:\pdc-lab-project
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-desktop.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/run-desktop.ps1
```

[Controls and shortcuts](premium-desktop.md) · [Obsidian screenshot](obsidian-network.png) · [Porcelain screenshot](porcelain-network.png)

## Implementation tracker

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

- The visual check opened all six workspaces in both themes at requested frame sizes of 1280×720, 1600×900 and 1920×1080, plus maximized. It also exercised overview, settings, guide, network configuration, report options and MPI validation. The linked screenshots capture the Swing content after one simulation step using temporary history.

## Scope and limitations

Only the current Windows display scale was exercised. Larger requested frames may exceed the physical screen. Component captures exclude native window borders. Physical multi-host TCP, MPI and remote cancellation remain unverified. The overview and settings remain dialogs. Theme selection is explicit. CUDA binaries still follow the build scripts' output paths. The overview reports available local information and does not infer remote availability or GPU utilization.
