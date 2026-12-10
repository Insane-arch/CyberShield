# Java and MPJ Build Script

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — PowerShell build script for core Java and MPJ sources.

## Purpose

The script compiles the core CyberShield classes and all MPJ
demonstrations with one command.

Script location:

```text
scripts/build-mpj.ps1
```

It performs compilation only. It does not execute simulations
or verify their results.

## Requirements

- A JDK with javac available through PATH.
- An extracted MPJ Express installation.
- MPJ_HOME pointing to the MPJ installation directory.
- Core sources in src/cybershield.
- MPJ sources in mpi-java/src.

The script checks for both lib/mpj.jar and lib/starter.jar.
The starter library is checked for availability but is not used
during compilation.

## Run

From the project directory in PowerShell:

```powershell
$env:MPJ_HOME = "D:\Tools\mpj-v0_44"

powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\build-mpj.ps1

$LASTEXITCODE
```

Set MPJ_HOME to the actual installation path on your computer.

The execution-policy option applies to the launched PowerShell
process; it does not permanently change the machine's policy.

## Build Sequence

1. Locate the project root relative to the script's directory.
2. Find javac.
3. Validate MPJ_HOME and the required MPJ libraries.
4. Discover core and MPJ Java source files.
5. Create output directories if needed.
6. Compile core Java sources.
7. Compile MPJ sources using mpj.jar and the compiled core classes.
8. Print the result and return an exit code.

Core source discovery checks Java files directly inside
src/cybershield.

MPJ source discovery searches mpi-java/src recursively.

Both compilation stages use UTF-8 source encoding.

## Output Directories

| Source group | Compiled output |
|---|---|
| Core Java | out |
| MPJ Java | out/mpi |

The script determines these paths from its own location.
It does not hardcode D:\CyberShield.

## Failure Handling

The script stops when it detects:

- Missing javac.
- An unset or blank MPJ_HOME.
- A missing required MPJ library.
- Missing source directories or no matching source files.
- A failed compilation stage.

If core compilation fails, MPJ compilation is not attempted.

| Exit code | Meaning |
|---|---|
| 0 | Both compilation stages succeeded |
| 1 | The script detected a build failure |

A successful build does not prove simulation correctness.
Run the relevant demonstrations separately.

## Observed Build Result

The verified run compiled:

| Source group | Files |
|---|---:|
| Core Java | 24 |
| MPJ Java | 4 |

Observed output:

```text
Compiling core Java sources: 24
Compiling MPJ Java sources: 4

BUILD PASS: Core and MPJ sources compiled successfully.
Core output: D:\CyberShield\out
MPJ output: D:\CyberShield\out\mpi
Compilation only; simulations were not executed.
```

PowerShell reported exit code 0.

Source counts may change as the project grows.

## Limitations

- The script does not install Java or MPJ Express.
- It does not run tests, simulations, or benchmarks.
- It does not delete existing compiled output.
- Classes from removed or renamed sources may remain in out.
- Failed compilation can leave earlier compiled classes in place.
- Its source discovery follows the current project structure.

## Related Documentation

- [MPJ setup](mpj-setup.md)
- [Configurable collective simulation](mpj-configuration.md)
## Successful Build Screenshot

![Core Java and MPJ compilation completing successfully](screenshots/mpj-build-success.png)

Figure 1: The build script compiles the core and MPJ Java sources,
reports BUILD PASS, and exits with code 0. This confirms successful
compilation; simulation execution is checked separately.
