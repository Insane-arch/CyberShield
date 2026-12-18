# CyberShield Obsidian 3.0.2 for Windows x64

Standalone release candidate with per-user setup, portable desktop and TCP Worker.
Includes Java, the CPU engines, the desktop CUDA executables, TCP classes and
MPJ Express. The Worker ZIP omits the GPU executables. The desktop includes both
launchers. The large download preserves the original Oracle JDK distribution.

The desktop checks GPU readiness in the background. Use Tools → Dependencies
for file hashes, runtime locations, memory and network details. The Worker
uses separate task and health ports. No listener starts until you choose Start.

The packages are unsigned and unpublished. Clean Windows installation,
cross-version upgrades, alternate GPU hardware and physical networking require
separate acceptance testing. See Verification-Report.md for measured coverage.
MPJ includes legacy Log4j 1.x. Restrict use to trusted project machines.
Review all component terms before distribution.
