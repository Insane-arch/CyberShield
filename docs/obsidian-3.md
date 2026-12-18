# CyberShield Obsidian 3.0

## Launch on Windows

Open **CyberShield.exe** in the generated CyberShield folder. Keep its app and runtime folders alongside it. The per-user MSI offers Start menu and desktop shortcuts. Use Windows Settings → Apps to remove an installed copy. Installation, shortcut registration and removal still need testing.

For optional workloads, open **View → Settings** and choose a trusted backend classes directory, MPJ Express installation and, in the packaged app, a CyberShield project containing your own CUDA builds. Restart after changing paths. Check **Application overview** for local dependencies. The MSI excludes CUDA, drivers, backend classes and MPJ.

## Demonstration controls

| Shortcut | Action |
| --- | --- |
| Ctrl+K | Filter enabled commands by words. Move with Up or Down, press Enter to run or Escape to close. |
| Ctrl+Shift+P | Present live results in fullscreen with larger readings and compact navigation. |
| Ctrl+Shift+F | Expand a diagram, chart, log or table and toggle back. |
| F11 or Escape | Toggle fullscreen with F11 or leave with Escape while the main frame has focus. |
| Alt+1 through Alt+6 | Change workspaces without restarting jobs. |
| Ctrl+L | Open the scenario laboratory. |
| Ctrl+Shift+N | Select an adapter and configure authorized workers. |
| Ctrl+Shift+M | View local resources and export readings. |

Start a simulation before entering presentation mode or use Ctrl+K to operate it. The palette calls existing enabled controls. Select a saved run to enable report commands. Right-click workspace navigation for focus and presentation options.

[Command palette](obsidian-commands.png) · [Presentation](obsidian-presentation.png) · [Desktop controls](premium-desktop.md)

## Scenario laboratory

1. Choose Chain, Ring or Star, set Computers and click **Build**. Set name, source, engine, steps and optional isolation and protection IDs. Zero disables that defence.
2. Drag nodes to move them, drag the background to pan and use the wheel to zoom. Click a node to inspect it. Choose **Toggle link**, then click another node to add or remove their connection. Removing a computer renumbers subsequent IDs. Reassign any source or defence on the node before removing it.
3. **Save** creates a new properties file containing graph, coordinates and settings. **Duplicate** queues a copy. Vary the draft, duplicate again and choose **Batch**. Copies and replay data are session-only. Save important drafts and export results before closing.
4. **Advise** evaluates no defence, source isolation, midpoint protection, both interventions together and any distinct current strategy on the same graph, source, engine and step limit. If the source is the midpoint, protection moves to node one. The deterministic ranking minimizes final compromises, then counts one intervention per isolated or protected computer. Ties retain candidate order. This fixed search covers a subset of all placements.
5. Select a result and choose **Apply selected** to copy it to the draft. **Edit graph** returns to the draft without applying a row. Drag the timeline, step, restart, pause or play at ½×, 1× or 2×. Playback reads recorded states. Displayed duration sums CPU step calls and excludes pool setup, recording and replay. Runs stop when stable or at the step limit.
6. **Report** saves the result set to a new PDF or HTML file. Mixed batches are descriptive comparisons. Compare defence effects only on matching initial graphs, sources and step limits.

The lab accepts 3–128 nodes, 1–128 steps, one source, one isolation and one protection, 40 undo entries and 24 batch copies. Large graphs may need zooming. Only Java sequential and pooled engines run these custom graphs.

![Actual containment trials](porcelain-laboratory.png)

On the pictured ring, all eight computers were compromised without intervention. Protection alone left seven compromised. Both isolation strategies left one. Source isolation ranked first because it required one intervention.

## Execution and diagnostics

**Performance comparison → Execution advisor** considers selected compatible modes with verified timings from the latest matching comparison for each scope. Computation and process wall time have separate rankings. CUDA compute excludes transfers. Remote TCP is excluded because availability is transient. Without evidence, collect a sequential baseline. No speedup is guaranteed.

**Distributed → Worker diagnostics** shows adapters, profile, task endpoints, last verified batch time, ranks, MPI prerequisites and machines-file information. Use only authorized dedicated IPv4 health ports. Leave unused rows blank. Round trips include connection establishment. A health reply describes availability at that instant. Verify computation by running a batch. See [Sultan's handoff](sultan-worker-handoff.md) for deployment and protocol details.

**Resource monitor** samples every three seconds while open and retains 60 readings. Application CPU and heap cover the JVM. Free RAM covers the system. NVIDIA device zero provides GPU load and memory readings when available. Execution durations appear in individual result views. [Actual resource readings](obsidian-resources.png)

**History and reports** retains CSV, plain text and Markdown. Save report also offers HTML and PDF. Direct PDF conversion uses locally installed Chrome or Edge with a temporary profile. If unavailable, save HTML and print from a browser. Review reports for paths and endpoints before sharing.

**Tools → Back up settings** saves theme, motion, sidebar preference, runtime paths and TCP timeouts to a new file. Choose **Restore settings backup** and review trusted paths before restarting. Window geometry, selected workspace and visible split locations are separate preferences. Interrupted work is never restored as completed.

## Build and verify

Use a Windows JDK with javac, jar and jpackage on PATH. The desktop targets Java 21. Combined checks require JDK 25 or newer. Run from the repository root.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-desktop.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/run-desktop.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-obsidian.ps1 -Desktop
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/package-obsidian.ps1 -SmokeTest
```

For the MSI, put compatible WiX tools on PATH and append `-Installer` to the packaging command. Local verification used WiX 3.14.1. Each build creates a new directory under `out/release-*`. The script copies the active Java home by default. Use `-RuntimeHome` for a compatible runtime with bin/java.exe. Review licensing and notices before external distribution. Generated binaries stay outside Git.

After building native executables and the backend with MPJ, use [the hardware verification command](obsidian.md#verification).

## Verification record

| Area | Observed result |
| --- | --- |
| Java checks | All 19 local desktop checks and 21 native application checks passed, covering 32 distinct suites. |
| GUI | Both themes, six workspaces, normal, maximized and fullscreen. Requested frame sizes of 1280×720, 1600×900 and 1920×1080. Additional shell checks passed with reduced motion and Java scale overrides 1 and 1.5. Ctrl+K opened presentation through search. Escape restored controls. |
| Computing | GUI saved 33 CPU simulation rows, 80 CPU benchmark rows, four RTX 3060 CUDA scenarios, three loopback TCP results, 12 local MPI tasks and four comparison modes. |
| Laboratory | Template round trips, duplicate ID rejection, pooled parity, undo, redo, batch, recommendation and replay passed. The packaged runtime completed 24 trials of a 128-node chain with a 64 MiB heap. This bounded check cannot rule out all leaks. |
| Reports | Escaping, legacy exports and direct PDF generation passed. The packaged runtime produced an eight-node ring PDF. |
| Distribution | App image startup and shutdown passed from a clean working directory. MSI extraction succeeded. Extracted JAR matched the image and the extracted launcher opened and closed. |
| Hosted CI | [Windows build, desktop checks, TCP and image smoke test](https://github.com/Insane-arch/CyberShield/actions/runs/50215452107) passed. |

Local unsigned MSI from application commit 77ed880 has SHA-256 `6F9EA6233CEF8D20BAFA64236BD211B8C8F9B51AA9ECED4E5B78FE89F562E4D1`. Future builds can differ.

One physical display was available at 125% Windows scaling. Oversized logical frames may extend beyond the screen. Screenshots capture running Swing content. Multi-monitor transitions, separate-machine installation, physical TCP and MPI, remote cancellation and Sultan's worker desktop and ZIP remain unverified. See the [development tracker](obsidian-roadmap.md).
