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
The distributed branch supports TCP simulations, persistent workers, health
monitoring, worker scheduling and local MPJ Express execution.

## Distributed documentation

- [TCP protocol and loopback commands](docs/socket-communication.md)
- [Batch scheduling and Java API](docs/distributed-batch.md)
- [Persistent workers and health checks](docs/persistent-worker-server.md)
- [Local MPJ batches and verification](docs/mpj-batch-simulation.md)
- [Socket benchmark method and results](docs/socket-benchmark.md)
- [Build and local verification](docs/distributed-verification.md)
- [Manual two-laptop integration handover](docs/sultan-manual-integration-handover.md)
- [Sultan development checkpoint](docs/sultan-development-progress.md)
