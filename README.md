# CyberShield

A Java project for the Parallel and Distributed Computing course.

## Author
Muhammad Hamza Naseer-247121
Sultan Majeed-247187
Air University Kharian Campus

## Objective
Simulate attack propagation through a virtual computer network
and compare containment strategies using sequential, parallel,
and distributed execution.

## Planned Features
- Generate a virtual network of computers and connections.
- Simulate compromise, isolation, and protection of computers.
- Compare three containment strategies.
- Implement a sequential baseline.
- Implement parallel execution using Java multithreading.
- Distribute simulation trials using socket-connected workers.
- Visualize network states and experiment results.
- Measure execution time, speedup, and efficiency.

## Evaluation Approach
Use identical scenarios and random seeds across execution modes.
Check that results agree before comparing performance.
Measure simulation performance separately from interface rendering.

## Scope
All attack behaviour takes place inside a software simulation.
The project does not execute malware or attack real computers.

## Technology
- Java
- Visual Studio Code
- Git and GitHub
- Java sockets for distributed communication

## Current Status
The Swing application implements local CPU and native CUDA simulation, CUDA benchmarks, CSV analysis, and diagnostics. Two-laptop deployment and the final integration handover are pending.

## Documentation

- [CPU parallelism dashboard and measurements](docs/cpu-parallelism-dashboard.md)
- [CUDA application build, usage, and verification](docs/cuda-application.md)
- [CUDA performance timing](docs/cuda-performance-timing.md)
- [CUDA block-size benchmark and measured results](docs/cuda-block-size-benchmark.md)
- [CUDA memory optimization and repeated measurements](docs/cuda-memory-optimization.md)
- [Benchmark CSV format and verification](docs/cuda-benchmark-export.md)
- [Optimization and comparison results](docs/cuda-synchronization-optimization.md)
- [Development roadmap](docs/development-roadmap.md)
- [Development progress](docs/development-progress.md)