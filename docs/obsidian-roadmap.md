# Obsidian 3.0 development tracker

Work is on `hamza-gui-upgrade`. Baseline `ccb2ecf` was clean and matched origin after fetching. The integrated backend sources match Sultan’s `origin/sultan-release-hardening` at `f5a7862`. The older distributed development tip was `7d89ad1`.

| Owner | Feature | Implementation and verification | Commit | Limits |
| --- | --- | --- | --- | --- |
| HAMZA | 1.1 shell, fullscreen, themes and responsive layouts | Reused. Fresh build, all 21 application checks, appearance, shell, reduced motion, fullscreen, network and dual theme visual run passed | ccb2ecf | Single Windows display |
| HAMZA | Palette, focus and presentation | Command checks, shell tests and palette capture passed | 1a4b127 | Only enabled actions appear |
| HAMZA | Scenario engine, serialization and advisor | Template round trips, 128 nodes, isolation, protection and CPU parity passed | a8a81d1 | Deterministic candidate set, single source, Java engines only |
| HAMZA | Editor, comparison and replay | UI test passed for undo, redo, batch, application and step selection | 4d04072 | 24 queued scenarios, 40 edits, 128 steps, 128 nodes |
| HAMZA | Execution advisor | Real comparison and mismatched configuration exclusion passed | 064ea35 | Remote availability is never inferred |
| HAMZA | Cluster dashboard | Two real health replies and stopped-worker rejection passed on loopback | a7bb380 | Health requires explicitly configured optional listener |
| SULTAN | Worker UI, ZIP and physical integration | Handoff prepared by HAMZA. Implementation and physical testing pending | 7bd652e | Requires separate development and two hosts |
| HAMZA | Print reports | Escaping, live laboratory report, PDF signature, legacy reporting and interaction tests passed | 2d7a850 | Requires installed Chrome or Edge for direct PDF |
| HAMZA | Windows packaging | Clean working directory launcher, shutdown and MSI build passed | e17cafe | Installer not installed. Optional dependencies external |
| HAMZA | Resource monitor | Visual capture showed JVM, RAM and GPU telemetry | c8b7ea5 | Device 0 only, 60 samples, unavailable if no NVIDIA utility |
| HAMZA | Settings and layout recovery | Round trip, invalid input and shell checks passed | 381609c | No interrupted execution is resumed |
| HAMZA | Replay safeguards | Duplicate node and draft protection regressions passed | 77ed880 | Saved scenario files are separate from batch history |
| HAMZA | Windows CI | [GitHub run 50215452107](https://github.com/Insane-arch/CyberShield/actions/runs/50215452107) passed compilation, local TCP, Swing checks and app image startup | cd7613f | Native GPU, MPJ and interactive focus checks stay local |

The [release guide](obsidian-3.md) records verification, limitations and the package identity. The earlier local image and MSI contain application code at 77ed880. Binaries remain outside Git.

## HAMZA · Mandatory Windows distribution

The 3.0.2 release candidate supersedes the earlier developer-oriented image. The [Windows build guide](windows/Build-and-Verification.md) covers reproducible packaging and the [verification report](windows/Verification-Report.md) records the tested scope. Generated binaries stay outside Git.

| Owner | Milestone | Evidence | Commits |
|---|---|---|---|
| HAMZA | Resolve installed resources and movable configuration | Portable preference round trip and user-data separation | c43529f |
| HAMZA | Standalone Worker | Adapter selection, dedicated health port, theme persistence and loopback shutdown | d72220b |
| HAMZA | Engine detection and recovery | Background CUDA trial, MPJ preflight, package hashes and F1 guidance | c5bef06, 02981bf, 46157ba |
| HAMZA | Complete installer and portable archives | Local Setup, shortcuts, installed launch and removal passed | 131f845, 3dfeb23 |
| HAMZA | Browser-independent reporting | Five-page offline PDF opened with Windows PDF API and direct export passed | dd1bbad, 6f0cf91 |
| HAMZA | Extracted package verification | Isolated PATH, CPU, native GPU, loopback TCP, local MPI, F11, themes, missing engines and masked GPU | 1b706b2, 5767446 |

Release gates still open include clean Windows 10 and 11 machines, physical non-NVIDIA and USB testing, physical multi-machine execution, a warning-free secondary-drive upgrade, distribution rights review, code signing and explicit publication approval. The tested upgrade preserved configuration but Windows Installer reported rollback-file permission warnings on D:. No system permissions were changed.
