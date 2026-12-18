# Windows release workflow

Use Windows x64 and a trusted build checkout. Run the following commands from the repository root under the intended user account. None of these scripts publishes a release.

## Build host

The reviewed inputs are Oracle JDK 27.0.1.0.3, CUDA Toolkit 12.8.1, Visual Studio Community 2026 with MSVC 14.44, WiX 3.14.1 binaries with their LICENSE.TXT, and MPJ Express 0.44. Provide JAVA_HOME, CUDA_PATH and MPJ_HOME in the build process. Pass the directory containing candle.exe and light.exe with -Wix. Do not change versions without updating the license review and notices.

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-obsidian.ps1 -Desktop
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/build-standalone.ps1 -Wix .\out\wix314-tools
```

Use the release directory printed by that build. The native build targets CUDA major architectures and checks the Windows import table. The desktop, coordinator and MPI classes compile separately. jpackage creates Windows launchers. The build restores omitted JDK files and compares every original Java file by SHA-256 to preserve Oracle's distribution. The installer uses the same upgrade UUID as 3.0.0. The portable marker is added only after building Setup. Each release is assembled in a fresh ignored path. ZIP metadata, executable timestamps and installer identifiers can vary between builds.

## Acceptance checks

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File scripts/check-standalone.ps1 -Release $release -Gpu -Pdf
```

Use an interactive desktop with focus available for F11 testing. The script checks the hashes, extracts both ZIPs into new paths with spaces and restricts PATH and Java, MPJ and CUDA environment settings inside the test process. It launches the packaged applications, compiles the external test harness using the bundled JDK, and runs the packaged engine and interface tests. Only the extracted test copies are altered during the missing-file checks. The script saves Worker screenshots in the printed evidence directory. Use -Gpu to require actual native GPU execution and -Pdf to additionally exercise direct conversion. The offline PDF test runs in both configurations.

The script leaves installation to an interactive tester. On a disposable, clean Windows account, verify Setup, a custom path, shortcuts, program startup, a version upgrade and removal. Compare per-user history and preferences before and after. Repeat on both Windows 10 and 11, with and without compatible GPU hardware. Use only authorized lab hosts for physical TCP and MPI tests. A reduced PATH on a developer host cannot establish clean-machine compatibility.

Record actual results alongside the artifacts in Verification-Report.md. Generate SHA256SUMS.txt after finalizing that report, excluding the checksum file itself. Review legal terms, signatures, source and release approvals before public distribution.

## Redistribution review

- [Oracle No-Fee Terms and Conditions](https://www.oracle.com/downloads/licenses/no-fee-license.html) cover the unmodified program and documentation under the applicable no-fee conditions.
- [CUDA 12.8 license and supplement](https://docs.nvidia.com/cuda/archive/12.8.0/eula/index.html) identify the permitted integrated runtime components and distribution conditions.
- [Microsoft redistribution list](https://learn.microsoft.com/en-us/visualstudio/releases/2026/redistribution) describes Visual Studio distribution rights subject to the developer license. The native programs use static release runtimes.
- MPJ Express supplies its MIT license and Apache Commons notices. [Apache Log4j 1.x license](https://logging.apache.org/log4j/1.x/license.html) and [end-of-life notice](https://logging.apache.org/log4j/1.x/project-info.html) apply to its legacy logger. Keep this dependency isolated from the desktop class path. Avoid untrusted networks and configuration.
- WiX provides its MS-RL license in the build distribution. The packages include notices for the build tools, Oracle, CUDA and MPJ. The project owner must confirm the applicable toolchain licenses and rights before publication.
