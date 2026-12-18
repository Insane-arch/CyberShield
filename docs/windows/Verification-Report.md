# CyberShield Obsidian 3.0.2 Windows verification

Run date 18 December 2026. Host Windows 11 Home x64 build 26300, standard access token, 20 logical processors and 16 GB memory. GPU NVIDIA GeForce RTX 3060 Laptop, CUDA runtime 12.8, driver API 13.5.

## Scope

Tests ran on a development laptop. The package harness extracted both ZIPs to new directories with spaces. It limited PATH to Windows directories and cleared Java, MPJ and CUDA configuration in its own process. The harness compiled against the packaged application with the bundled compiler. Swing and engine checks used the extracted JAR and runtime. Launch and shutdown checks used the actual Windows executables.

## Results

The final build used desktop source through 6f0cf91, the packaging script at 3dfeb23 and the package harness at 5767446. WiX rejected a nested install path during the build. The installer and ZIP stages were rerun using the same verified image and the corrected single-folder destination. The harness verified 232 desktop and 228 Worker application files.

- Desktop regression suite passed 20 checks, including the portable preference round trip, manifest corruption, CPU and history checks, theme switching and fullscreen restoration in six workspaces.
- Native and distributed regression suite passed 21 checks including CUDA execution, benchmark parsing, TCP and local MPJ. These two suites overlap. The final PDF recovery edit also received targeted export checks.
- Portable launch and normal shutdown passed for both launchers. Both ZIPs passed archive checksum, extraction and application file verification.
- The Worker started a real loopback server and reported Ready through its health endpoint. Obsidian and Porcelain screenshots were captured. The selected theme persisted and the health port stopped responding after Stop.
- Sequential containment and five CPU schedules passed. Native CUDA verified three workloads against CPU results. Four precompiled native programs directly import only KERNEL32.dll. NVIDIA drivers are loaded at runtime.
- Local TCP coordinator and worker integration passed. Local MPJ verified 12 tasks at each of 1, 3, 5 and 12 ranks.
- The extracted application passed F11 and Escape tests across all six workspaces including modal handling, active simulation, theme and window restoration.
- HTML, history export and PDF checks passed. The Windows PDF API opened a five-page browser-free report. The fallback rasterizes each page. The optional browser path can provide selectable text.
- With the CUDA executable removed from a test copy, the desktop launched and CPU checks passed. Hiding the GPU through CUDA_VISIBLE_DEVICES also disabled GPU execution. Removing mpiExp.jar disabled MPI while the Worker remained usable. The harness restored the affected files.

## Installer

The 3.0.1 wizard accepted a custom directory with spaces on D: and displayed desktop and Start menu options. Both installed applications opened and closed. The 3.0.2 upgrade candidate replaced that installation. Windows Installer issued repeated access-denied warnings on D: rollback files during removal of the old version. The wizard completed after those warnings were acknowledged. Both launchers worked. Uninstallation returned 0. The per-user preference fingerprint and 22 history file hashes matched before and after. No permissions were changed.

The final rebuild includes a browser-failure recovery fix and a dedicated installation folder under LocalAppData. The final Setup executable installed with exit code 0 in the default CyberShield Desktop directory under LocalAppData. Version 3.0.2 and the CyberShield publisher appeared in Windows. The desktop shortcut and both Start menu entries were present. Both installed launchers started and closed. The registered uninstall command returned 0, the shortcuts were removed, and the preference fingerprint and all 22 history hashes remained unchanged. The final rebuild was tested as a fresh installation on this development machine. Only the earlier candidate underwent an in-place upgrade. Verify the chosen target folder during upgrades.

## Acceptance limits

No clean VM, Windows 10 host, physical non-NVIDIA computer, second laptop, USB drive or external network was tested. A masked GPU checks software behavior only. Desktop regression tests exercise representative workflows. They do not certify every manual interaction or every supported GPU. The secondary-drive upgrade warning remains a limitation. The packages have no code-signing certificate and have not been published.

See Installation-Guide.md for recovery, Release-Notes.md for limitations, Third-Party-Licenses.txt for distribution conditions and SHA256SUMS.txt for hashes. The source tree contains scripts/build-standalone.ps1, scripts/check-standalone.ps1 and docs/windows/Build-and-Verification.md.
