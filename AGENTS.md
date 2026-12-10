# CyberShield — Integrated Project

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

Air University, Kharian Campus
Parallel and Distributed Computing — Fall 2026

## Implementation Ownership

Hamza:
- Sequential and parallel CPU execution
- CUDA GPU implementation
- Desktop GUI
- Performance comparison
- Application integration

Sultan:
- TCP distributed execution
- MPI and MPJ Express
- Worker management and scheduling
- Distributed reliability and diagnostics
- Distributed performance measurements

## Repository Architecture

- src/: Desktop application and CPU implementation
- cuda/: Native CUDA implementation
- scripts/: Desktop and CUDA automation
- backend/: Distributed TCP and MPI implementation
- docs/: Documentation and verification evidence

The desktop and distributed backend must be compiled into
separate class directories. Do not combine incompatible
classes into a single classpath.

## Development Rules

- Preserve both members' implementation history.
- Verify functionality before committing changes.
- Create independently useful commits.
- Stage and review relevant changes.
- Do not commit generated binaries or temporary files.
- Preserve genuine experimental measurements.
- Clearly distinguish verified and unverified results.
- Keep all attack propagation within the synthetic model.
- Use only authorized network endpoints for distributed tests.

## Release Verification

- Build the desktop application.
- Build CUDA executables.
- Build the distributed backend.
- Verify local TCP and MPI compatibility.
- Verify physical distributed deployment where available.
- Confirm history and report export.
- Review documentation and release instructions.

The original development branches remain available as
historical records of the individual implementations.