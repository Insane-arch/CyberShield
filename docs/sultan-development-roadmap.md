# Sultan distributed development roadmap

# PART II — COMPLETE SEQUENTIAL IMPLEMENTATION ROADMAP

The following roadmap preserves Sultan's original 15-stage allocation.

The detailed milestone descriptions define the engineering sequence for remaining development.

Reconcile the roadmap against the actual repository before starting.

Do not repeat features already implemented and verified.

Do not assume that all 379 milestones require new commits.

## 10. STAGE S1 — DISTRIBUTED ARCHITECTURE FOUNDATION

Planned milestones: 103–124.

### Phase 1 — Architecture and execution contracts

- 103: Distributed execution configuration model.
- 104: Worker endpoint representation.
- 105: Endpoint address validation.
- 106: Endpoint port validation.
- 107: Structured distributed execution request.
- 108: Structured distributed task result.
- 109: Distributed execution status model.
- 110: Distributed execution error representation.

### Phase 2 — Simulation integration

- 111: Sequential simulation reference adapter.
- 112: Distributed scenario representation.
- 113: Common workload configuration.
- 114: Distributed workload validation.
- 115: Expected result representation.
- 116: Local versus remote result comparison.
- 117: Distributed result consistency validation.

### Phase 3 — Architecture verification

- 118: Configuration regression tests.
- 119: Endpoint validation tests.
- 120: Simulation adapter verification.
- 121: Result consistency tests.
- 122: Distributed architecture dependency review.
- 123: Architecture usage documentation.
- 124: Foundation integration verification.

Reuse existing simulation infrastructure.

Do not create a competing network simulator.

Distributed execution must preserve the existing CyberShield simulation semantics.

## 11. STAGE S2 — SOCKET PROTOCOL AND COMMUNICATION

Planned milestones: 125–150.

### Phase 1 — Structured communication protocol

- 125: Distributed task message model.
- 126: Task identifier representation.
- 127: Task count validation.
- 128: Simulation parameter validation.
- 129: Binary task encoding.
- 130: Binary task decoding.
- 131: Distributed response model.
- 132: Binary response encoding.
- 133: Binary response decoding.
- 134: Response identifier validation.

### Phase 2 — Communication infrastructure

- 135: Socket connection configuration.
- 136: Configurable connection timeout.
- 137: Configurable read timeout.
- 138: Socket resource lifecycle management.
- 139: Request transmission service.
- 140: Response reception service.
- 141: Communication exception classification.
- 142: Endpoint-specific communication diagnostics.
- 143: Protocol compatibility handling.
- 144: Bounded message validation.

### Phase 3 — Communication testing

- 145: Task encoding regression tests.
- 146: Response decoding regression tests.
- 147: Invalid message tests.
- 148: Local socket round-trip tests.
- 149: Protocol compatibility tests.
- 150: Socket communication technical documentation.

Preserve the existing binary protocol unless versioned extensions are necessary.

Do not make incompatible changes without documenting migration requirements.

Use controlled loopback and authorized project endpoints only.

## 12. STAGE S3 — WORKER INFRASTRUCTURE

Planned milestones: 151–178.

### Phase 1 — Worker configuration

- 151: Structured worker configuration.
- 152: Worker bind address validation.
- 153: Worker port configuration.
- 154: Worker read timeout configuration.
- 155: Worker session limit configuration.
- 156: Worker command-line validation.

### Phase 2 — Worker execution

- 157: Worker server lifecycle management.
- 158: Worker connection acceptance.
- 159: Independent session processing.
- 160: Distributed task batch reception.
- 161: Worker task validation.
- 162: Worker simulation execution adapter.
- 163: Worker result transmission.
- 164: Persistent worker session handling.

### Phase 3 — Reliability and statistics

- 165: Worker read timeout handling.
- 166: Invalid request handling.
- 167: Failed session isolation.
- 168: Persistent session recovery.
- 169: Successful session accounting.
- 170: Failed session accounting.
- 171: Completed task accounting.
- 172: Worker execution summary.
- 173: Worker shutdown and exit status handling.

### Phase 4 — Verification

- 174: Worker configuration tests.
- 175: Persistent session tests.
- 176: Failed session recovery tests.
- 177: Single-session compatibility tests.
- 178: Worker infrastructure technical documentation.

Persistent sessions, configurable timeouts and failure recovery were previously implemented.

Inspect and verify those implementations instead of rewriting them unnecessarily.

Preserve backward-compatible worker commands.

## 13. STAGE S4 — COORDINATOR INFRASTRUCTURE

Planned milestones: 179–206.

### Phase 1 — Coordinator configuration

- 179: Structured coordinator configuration.
- 180: Configurable worker endpoint collection.
- 181: Duplicate endpoint validation.
- 182: Host resolution validation.
- 183: Coordinator timeout configuration.
- 184: Coordinator execution option validation.

### Phase 2 — Distributed execution

- 185: Distributed execution request builder.
- 186: Scenario-to-worker assignment.
- 187: Independent worker request execution.
- 188: Concurrent worker request management.
- 189: Worker response collection.
- 190: Thread completion synchronization.
- 191: Local reference execution.
- 192: Local and remote result aggregation.
- 193: Distributed correctness verification.
- 194: Structured distributed execution summary.

### Phase 3 — Coordinator reliability

- 195: Connection failure diagnostics.
- 196: Read timeout diagnostics.
- 197: Invalid task response detection.
- 198: Invalid compromised total detection.
- 199: Worker failure collection.
- 200: Partial execution failure handling.
- 201: Interruption handling.
- 202: Coordinator exit status consistency.

### Phase 4 — Verification

- 203: Coordinator configuration tests.
- 204: Concurrent worker execution tests.
- 205: Coordinator failure regression tests.
- 206: Coordinator architecture documentation.

Do not replace proven coordinator behavior without justification.

Ensure healthy worker execution remains independent of failures affecting another endpoint.

Never report successful distributed comparison when required results are missing or invalid.

## 14. STAGE S5 — MPI AND MPJ EXPRESS

Planned milestones: 207–236.

### Phase 1 — Environment and execution foundation

- 207: MPJ Express environment discovery.
- 208: MPI dependency validation.
- 209: MPI execution configuration.
- 210: MPI rank count validation.
- 211: MPI rank identification.
- 212: Communicator size verification.

### Phase 2 — Point-to-point communication

- 213: MPI message representation.
- 214: Blocking send implementation.
- 215: Blocking receive implementation.
- 216: Rank-specific task dispatch.
- 217: Rank-specific result collection.
- 218: Point-to-point communication verification.

### Phase 3 — Collective communication

- 219: Broadcast-based configuration distribution.
- 220: Rank workload partitioning.
- 221: Scatter-based task distribution where applicable.
- 222: Gather-based result collection.
- 223: Reduction-based result aggregation.
- 224: Collective synchronization.
- 225: Collective simulation correctness validation.

### Phase 4 — Advanced MPI execution

- 226: Multi-rank scenario execution.
- 227: Distributed batch simulation.
- 228: Uneven task allocation.
- 229: Idle-rank handling.
- 230: Non-blocking communication where supported.
- 231: MPI execution error reporting.

### Phase 5 — Verification and documentation

- 232: Rank configuration tests.
- 233: Point-to-point regression tests.
- 234: Collective communication regression tests.
- 235: Local multi-rank integration verification.
- 236: MPI architecture and execution documentation.

Inspect the actual installed MPI implementation.

MPJ Express and Microsoft MPI are not interchangeable without appropriate integration.

Do not assume that a Java MPI binding can execute directly using a native MPI runtime.

Do not introduce unsupported MPI functions merely to satisfy milestone names.

Physical multi-laptop MPI execution remains reserved for manual integration unless explicitly authorized and available.

## 15. STAGE S6 — DISTRIBUTED MESSAGING AND WORKLOAD PARTITIONING

Planned milestones: 237–264.

### Phase 1 — Workload architecture

- 237: Distributed workload model.
- 238: Independent scenario task representation.
- 239: Distributed task batch representation.
- 240: Unique task identifier allocation.
- 241: Workload configuration validation.
- 242: Deterministic task generation.

### Phase 2 — Partitioning strategies

- 243: Equal workload partitioning.
- 244: Uneven workload partitioning.
- 245: Contiguous task partitioning.
- 246: Round-robin task partitioning.
- 247: Rank-based workload assignment.
- 248: Worker-based workload assignment.
- 249: Remainder task distribution.
- 250: Excess-worker and idle-rank handling.

### Phase 3 — Distributed messaging

- 251: Structured batch request representation.
- 252: Batch task serialization.
- 253: Batch task deserialization.
- 254: Batch response representation.
- 255: Batch response serialization.
- 256: Batch result collection.
- 257: Missing result detection.
- 258: Duplicate result detection.

### Phase 4 — Verification

- 259: Equal partitioning tests.
- 260: Uneven partitioning tests.
- 261: Small workload boundary tests.
- 262: Batch messaging regression tests.
- 263: Distributed workload consistency verification.
- 264: Messaging and partitioning documentation.

Distinguish independent scenario partitioning from partitioning one network simulation across ranks.

If implementing a genuinely partitioned single simulation, preserve correct propagation semantics and verify cross-partition state exchange.

Do not describe independent scenario batches as distributed graph partitioning.

## 16. STAGE S7 — DYNAMIC SCHEDULING AND LOAD BALANCING

Planned milestones: 265–292.

### Phase 1 — Scheduling architecture

- 265: Distributed scheduler interface.
- 266: Distributed scheduling configuration.
- 267: Worker capability representation.
- 268: Worker task allocation model.
- 269: Distributed task queue representation.
- 270: Task execution state model.

### Phase 2 — Static scheduling

- 271: Equal static task allocation.
- 272: Round-robin scheduling.
- 273: Worker capacity-aware allocation.
- 274: Static assignment validation.
- 275: Static scheduler execution adapter.
- 276: Static scheduling regression tests.

### Phase 3 — Dynamic scheduling

- 277: Pending distributed task queue.
- 278: Thread-safe distributed task dispatch.
- 279: Available worker selection.
- 280: Dynamic task assignment.
- 281: Worker completion notification.
- 282: Automatic next-task allocation.
- 283: Dynamic result collection.
- 284: Dynamic scheduler completion detection.

### Phase 4 — Load balancing

- 285: Per-worker workload accounting.
- 286: Worker execution duration tracking.
- 287: Workload imbalance measurement.
- 288: Least-loaded worker selection.
- 289: Load-aware scheduling policy.
- 290: Dynamic scheduling tests.
- 291: Static versus dynamic scheduling verification.
- 292: Distributed scheduling documentation.

Use the existing simulation and worker infrastructure.

Do not duplicate Hamza's local CPU scheduling implementations unnecessarily.

Focus on distributing independent work across network-connected workers or MPI ranks.

## 17. STAGE S8 — WORKER HEALTH AND MONITORING

Planned milestones: 293–314.

### Phase 1 — Worker status architecture

- 293: Worker availability status model.
- 294: Worker lifecycle status representation.
- 295: Worker registration representation.
- 296: Worker status collection.
- 297: Last successful communication tracking.
- 298: Worker diagnostic information model.

### Phase 2 — Availability monitoring

- 299: Non-destructive worker availability mechanism.
- 300: Versioned worker health message where necessary.
- 301: Health response validation.
- 302: Configurable monitoring timeout.
- 303: Worker availability assessment.
- 304: Unresponsive worker classification.
- 305: Worker recovery status tracking.
- 306: Worker availability refresh service.

### Phase 3 — Distributed diagnostics

- 307: Active worker count reporting.
- 308: Unavailable worker count reporting.
- 309: Worker task execution status.
- 310: Worker diagnostic summary.
- 311: Structured worker monitoring results.
- 312: Worker monitoring regression tests.
- 313: Monitoring and execution compatibility tests.
- 314: Worker health monitoring documentation.

Do not implement a raw TCP connectivity probe that unintentionally consumes a single-use worker session.

Health monitoring must be compatible with the worker protocol and configured session limits.

If the existing architecture cannot support health checks safely, implement an appropriate versioned mechanism or document the limitation.

## 18. STAGE S9 — FAULT TOLERANCE AND DISTRIBUTED RECOVERY

Planned milestones: 315–346.

### Phase 1 — Failure classification

- 315: Structured distributed failure model.
- 316: Retryable communication failure classification.
- 317: Non-retryable protocol failure classification.
- 318: Worker connection refusal handling.
- 319: Connection timeout handling.
- 320: Read timeout handling.

### Phase 2 — Automatic retries

- 321: Retry configuration model.
- 322: Maximum retry validation.
- 323: Retry delay validation.
- 324: Bounded retry execution.
- 325: New socket creation for retry attempts.
- 326: Retry attempt diagnostics.
- 327: Retry exhaustion handling.
- 328: Successful retry recovery reporting.
- 329: Retry interruption handling.
- 330: Automatic retry regression tests.

### Phase 3 — Task recovery

- 331: Failed task state tracking.
- 332: Recoverable task representation.
- 333: Retry safety classification.
- 334: Failed task requeue mechanism.
- 335: Available alternative worker selection.
- 336: Task reassignment policy.
- 337: Reassigned task execution.
- 338: Duplicate completion protection.
- 339: Result aggregation after recovery.
- 340: Recovery statistics.

### Phase 4 — Fault tolerance verification

- 341: Retry success tests.
- 342: Retry exhaustion tests.
- 343: Worker unavailability recovery tests.
- 344: Non-retryable response validation tests.
- 345: Distributed recovery regression verification.
- 346: Fault tolerance technical documentation.

Retries must be bounded.

Default retry behavior must remain compatible with existing implementations.

Retry only simulation operations that are safe to repeat.

A lost response may cause duplicate computation.

Do not claim exactly-once execution unless it is genuinely implemented and verified.

Do not retry invalid task identifiers or invalid simulation results without an appropriate documented recovery policy.

## 19. STAGE S10 — DISTRIBUTED BENCHMARKING AND PERFORMANCE METRICS

Planned milestones: 347–374.

### Phase 1 — Benchmark configuration

- 347: Distributed benchmark configuration.
- 348: Network size selection.
- 349: Simulation step selection.
- 350: Worker count selection.
- 351: MPI rank count selection.
- 352: Warmup and trial configuration.

### Phase 2 — Timing and execution measurement

- 353: Sequential reference timing.
- 354: Coordinator dispatch timing.
- 355: Worker execution timing.
- 356: Distributed end-to-end timing.
- 357: MPI execution timing.
- 358: Message communication timing where measurable.
- 359: Retry and recovery overhead measurement.
- 360: Per-worker execution metrics.

### Phase 3 — Performance analysis

- 361: Structured benchmark result model.
- 362: Minimum and maximum timing calculation.
- 363: Mean execution timing calculation.
- 364: Median execution timing calculation.
- 365: Standard deviation calculation.
- 366: Distributed speedup calculation.
- 367: Distributed efficiency calculation.
- 368: Throughput calculation.
- 369: Load imbalance analysis.

### Phase 4 — Export and verification

- 370: Distributed benchmark CSV export.
- 371: MPI benchmark result export.
- 372: Benchmark calculation regression tests.
- 373: Actual locally available distributed benchmarks.
- 374: Distributed performance documentation.

Use equivalent workloads when comparing sequential, distributed and MPI execution.

Measure process startup separately where meaningful.

Do not describe total round-trip time as pure network latency.

Do not fabricate distributed performance improvements.

## 20. STAGE S11 — DISTRIBUTED SCALABILITY

Planned milestones: 375–400.

### Phase 1 — Configurable distributed execution

- 375: Variable worker-count execution.
- 376: Configurable distributed task count.
- 377: Configurable simulation workload size.
- 378: Configurable scenario batch size.
- 379: Worker endpoint list validation.
- 380: Dynamic result collection sizing.

### Phase 2 — Scalability architecture

- 381: Multi-worker execution planning.
- 382: Worker capacity constraints.
- 383: Bounded concurrent request execution.
- 384: Distributed queue capacity management.
- 385: Batch dispatch optimization.
- 386: Worker process reuse.
- 387: Distributed connection overhead analysis.
- 388: Resource lifetime optimization.

### Phase 3 — Scalability measurement

- 389: Worker-count benchmark sweep.
- 390: MPI rank-count benchmark sweep.
- 391: Workload-size benchmark sweep.
- 392: Strong scaling measurement.
- 393: Weak scaling measurement where workload semantics permit.
- 394: Scalability result aggregation.
- 395: Scalability efficiency analysis.
- 396: Scalability CSV export.

### Phase 4 — Verification

- 397: Variable worker-count tests.
- 398: Larger workload correctness tests.
- 399: Local scalability benchmark verification.
- 400: Distributed scalability documentation.

Use actual measured behavior.

Multiple worker processes on one laptop share CPU and memory resources.

Do not present local process scalability as proof of physical multi-machine scalability.

Avoid unnecessary expensive benchmark runs.

## 21. STAGE S12 — DISTRIBUTED APPLICATION INTEGRATION

Planned milestones: 401–423.

Coordinate with Hamza's existing unified CyberShield application architecture.

Do not modify Hamza's development branch.

### Phase 1 — Integration contracts

- 401: Distributed application integration requirements.
- 402: Compatible execution configuration interface.
- 403: Structured distributed execution request contract.
- 404: Structured distributed result contract.
- 405: Worker status integration contract.
- 406: Distributed performance metric contract.

### Phase 2 — Socket execution adapters

- 407: Coordinator application execution adapter.
- 408: Worker startup execution adapter.
- 409: Worker endpoint configuration adapter.
- 410: Background distributed execution interface.
- 411: Distributed progress reporting interface.
- 412: Distributed cancellation or interruption interface.
- 413: Distributed error reporting adapter.

### Phase 3 — MPI execution adapters

- 414: MPI environment discovery interface.
- 415: MPI execution configuration adapter.
- 416: MPI process execution adapter.
- 417: MPI structured output representation.
- 418: MPI result parsing.
- 419: MPI error reporting adapter.

### Phase 4 — Integration verification

- 420: Distributed adapter integration tests.
- 421: MPI adapter integration tests.
- 422: Common result and benchmark format verification.
- 423: Application integration contract documentation.

Hamza owns the main Swing GUI.

Sultan owns the distributed backend and its integration interfaces.

Do not create a competing final graphical application.

Do not redesign Hamza's application.

Expose reliable, documented interfaces that Hamza can connect to the Distributed Computing and MPI sections of CyberShieldGUI.

Where direct integration requires changes in Hamza's branch, document the required changes for manual integration.

## 22. STAGE S13 — BUILD AND EXECUTION AUTOMATION

Planned milestones: 424–443.

### Phase 1 — Build automation

- 424: Java distributed build configuration.
- 425: Distributed Java compilation script.
- 426: MPJ compilation dependency validation.
- 427: MPI build automation.
- 428: Build output directory management.
- 429: Build error reporting.

### Phase 2 — Execution automation

- 430: Configurable worker launch script.
- 431: Multi-worker startup automation.
- 432: Persistent worker launch configuration.
- 433: Coordinator execution script.
- 434: Local distributed demonstration launcher.
- 435: MPI execution launcher.
- 436: Distributed benchmark launcher.

### Phase 3 — Testing automation

- 437: Distributed regression suite launcher.
- 438: MPI regression suite launcher.
- 439: Combined distributed verification command.
- 440: Project-owned process cleanup automation.
- 441: Automated execution result reporting.
- 442: Build and execution workflow verification.
- 443: Automation technical usage documentation.

Use existing PowerShell scripts wherever possible.

Do not create multiple competing scripts for identical operations.

Scripts must:

- Validate required dependencies.
- Use project-relative paths.
- Support Windows PowerShell.
- Return correct exit codes.
- Handle paths containing spaces.
- Clean up only project-owned resources.
- Avoid unnecessary administrator privileges.
- Avoid permanent system-wide configuration changes.

Do not disable system security or firewall protection indiscriminately.

## 23. STAGE S14 — COMPREHENSIVE INTEGRATION TESTING AND STABILIZATION

Planned milestones: 444–463.

### Phase 1 — Socket subsystem verification

- 444: Socket protocol regression verification.
- 445: Worker lifecycle regression verification.
- 446: Persistent session regression verification.
- 447: Coordinator configuration regression verification.
- 448: Multi-worker correctness verification.
- 449: Worker timeout regression verification.
- 450: Coordinator timeout regression verification.
- 451: Retry and recovery regression verification.

### Phase 2 — Scheduling and MPI verification

- 452: Distributed workload partitioning verification.
- 453: Static scheduling verification.
- 454: Dynamic scheduling verification.
- 455: Load balancing verification.
- 456: MPI point-to-point verification.
- 457: MPI collective communication verification.
- 458: Local multi-rank correctness verification.

### Phase 3 — Final stabilization

- 459: Benchmark and export verification.
- 460: Distributed integration adapter verification.
- 461: Resource cleanup and failure-path verification.
- 462: Complete local distributed regression execution.
- 463: Stability and integration testing documentation.

Use existing automated tests instead of duplicating them.

If these verification milestones reveal a genuine defect, implement and commit the corresponding fix.

Do not manufacture new source changes merely because an existing test passes.

Physical integration with Hamza's laptop is not part of this stage.

## 24. STAGE S15 — FINAL INTEGRATION PREPARATION AND HANDOVER

Planned milestones: 464–481.

### Phase 1 — Integration readiness

- 464: Distributed subsystem dependency inventory.
- 465: Worker and coordinator compatibility review.
- 466: MPI environment compatibility review.
- 467: Distributed backend integration contract review.
- 468: Benchmark schema compatibility review.
- 469: Local distributed execution readiness verification.

### Phase 2 — Manual integration preparation

- 470: Two-laptop network configuration instructions.
- 471: Worker bind address and port configuration.
- 472: Coordinator launch instructions.
- 473: Restricted firewall configuration instructions.
- 474: Physical MPI execution requirements.
- 475: Local versus distributed correctness checklist.
- 476: Manual troubleshooting and recovery instructions.

### Phase 3 — User responsibilities and final handover

- 477: Physical two-laptop socket integration — USER RESPONSIBILITY.
- 478: Physical multi-machine MPI verification — USER RESPONSIBILITY.
- 479: Final local engineering verification summary.
- 480: Technical documentation consistency review.
- 481: Complete manual integration handover.

Milestones 477 and 478 must remain explicitly marked USER RESPONSIBILITY until physically performed and verified by the project members.

Do not generate artificial replacement commits for these milestones.

Do not claim physical distributed testing has been completed.

Stop at the agreed engineering handover.

Final university submission work is outside your scope.

# Advanced engineering extension

# PART II — OUTSTANDING ORIGINAL ENGINEERING WORK

## 9. MILESTONE 385 — DYNAMIC MULTI-TASK CONNECTION BATCHING

Priority: HIGH.

The existing fixed worker protocol supports multiple tasks in one connection.

The dynamic scheduler currently uses one request per connection to simplify reassignment and cancellation.

Complete the optional optimization only if correctness and reliability can be preserved.

Implement appropriate independently meaningful changes covering:

### Phase 1 — Batch execution architecture

- Configurable dynamic connection batch size.
- Batch size validation.
- Compatible batch request configuration.
- Dynamic task batch formation.
- Per-task identifier preservation.
- Ordered response collection.
- Completed-prefix accounting.

### Phase 2 — Failure handling

- Partial response handling.
- Completed task preservation.
- Unfinished task recovery.
- Ambiguous lost-response classification.
- Safe task replay.
- Duplicate terminal completion prevention.
- Bounded task reassignment.
- Batch cancellation and interruption.

### Phase 3 — Measurement

- Actual connection count measurement.
- Per-connection task accounting.
- Batch execution timing.
- Connection establishment overhead comparison.
- Equivalent workload comparison against single-task connections.

### Phase 4 — Verification

- Successful multi-task connection test.
- Failure after a completed task prefix.
- Lost-response recovery test.
- Invalid response handling.
- Cancellation during batch execution.
- Retry exhaustion handling.
- Result ordering verification.
- Backward compatibility.
- Actual connection savings benchmark.
- Technical documentation.

Acceptance criteria:

- Previously completed tasks are not reported as unfinished.
- Unfinished tasks remain eligible for safe reassignment.
- Completed results are not emitted twice.
- Cancellation remains bounded.
- Existing timeout and retry semantics remain accurate.
- Default behavior remains backward compatible.
- All reported performance improvements are based on measured results.

Do not claim exactly-once remote execution.

Duplicate computation may occur if a response is lost, even when the coordinator accepts only one terminal result.

If batching cannot be implemented safely within the available time, preserve the existing reliable scheduler and record the optimization as deferred.

# PART III — ADVANCED SEQUENTIAL ENGINEERING ROADMAP

## 10. STAGE S16 — DISTRIBUTED GRAPH PARTITIONING

Planned milestones: 482–505.

Priority: CRITICAL.

Objective:

Implement genuine partitioning of a single synthetic network simulation across multiple MPI ranks.

The existing independent scenario execution mode must remain operational.

Do not confuse independent scenario-level distribution with graph-level parallelism.

### Phase 1 — Graph partition representation

- 482: Distributed graph partition configuration.
- 483: Global computer identifier representation.
- 484: Local partition identifier mapping.
- 485: Partition ownership representation.
- 486: Partition boundary representation.
- 487: Cross-partition edge representation.

### Phase 2 — Partition construction

- 488: Contiguous graph partitioning.
- 489: Balanced partition-size calculation.
- 490: Uneven graph partition handling.
- 491: Global-to-local identifier translation.
- 492: Cross-partition neighbour discovery.
- 493: Partition topology validation.

### Phase 3 — Distributed graph simulation

- 494: Partition-local simulation state.
- 495: Boundary infection state representation.
- 496: Partition-local propagation execution.
- 497: Cross-partition infection state application.
- 498: Distributed simulation step coordination.
- 499: Distributed defence-state handling.
- 500: Global compromised computer aggregation.

### Phase 4 — Verification

- 501: Graph partition construction regression tests.
- 502: Cross-partition propagation correctness tests.
- 503: Distributed isolation and protection correctness tests.
- 504: Sequential versus partitioned simulation equivalence verification.
- 505: Distributed graph partitioning technical documentation.

Acceptance criteria:

- Every simulated computer has exactly one owning partition.
- Global identifiers remain consistent.
- Cross-partition edges are preserved.
- Each rank processes its assigned simulation state.
- Partition boundary communication preserves sequential semantics.
- Isolation and protection behavior remain correct.
- The distributed result matches the appropriate sequential reference.
- Newly compromised states propagate according to the original simulation's actual step semantics.

Test:

- One rank.
- Multiple ranks.
- Uneven partition sizes.
- Small networks.
- Zero simulation steps.
- Different defence scenarios.
- Infection propagation across rank boundaries.
- Excess ranks where supported.

Begin with the existing deterministic chain network.

Support additional topologies only when the existing simulation architecture and sequential reference support them correctly.

Do not modify Hamza's shared simulation semantics merely to simplify the MPI implementation.

## 11. STAGE S17 — ADVANCED MPI COMMUNICATION

Planned milestones: 506–527.

Priority: CRITICAL.

Objective:

Implement correct and efficient communication between distributed graph partitions.

### Phase 1 — Boundary communication architecture

- 506: Boundary exchange message model.
- 507: Boundary exchange buffer allocation.
- 508: MPI message tag allocation.
- 509: Boundary communication plan.
- 510: Synchronous partition state exchange.
- 511: Boundary state validation.

### Phase 2 — Advanced communication strategies

- 512: Deadlock-safe blocking exchange.
- 513: Non-blocking receive coordination.
- 514: Non-blocking send coordination.
- 515: MPI request completion management.
- 516: Communication/computation overlap where supported.
- 517: Boundary state buffer reuse.

### Phase 3 — Distributed synchronization

- 518: Step-level state consistency verification.
- 519: Global convergence detection.
- 520: Collective termination decision.
- 521: Global defence-state consistency.
- 522: Communication strategy configuration.

### Phase 4 — Verification and documentation

- 523: Blocking exchange regression tests.
- 524: Non-blocking exchange regression tests.
- 525: Deadlock and bounded execution verification.
- 526: Communication strategy equivalence benchmarks.
- 527: Advanced MPI communication documentation.

Requirements:

- Inspect MPJ Express 0.44 APIs before selecting communication operations.
- Do not assume support for modern native MPI features absent from MPJ.
- Preserve send buffers until non-blocking requests have completed.
- Handle communication completion correctly.
- Ensure each rank participates in required collectives.
- Avoid deadlocks.
- Use bounded process-level test deadlines.
- Distinguish measured communication time from aggregate execution time.
- Report actual overlap only when measurement supports it.

## 12. STAGE S18 — DISTRIBUTED CHECKPOINTING AND RESILIENCE

Planned milestones: 528–549.

Priority: HIGH.

Objective:

Support safe recovery of synthetic distributed experiments after interruption or failure.

### Phase 1 — Checkpoint architecture

- 528: Distributed checkpoint configuration.
- 529: Versioned checkpoint metadata.
- 530: Workload identity and configuration fingerprint.
- 531: Simulation progress representation.
- 532: Completed task result representation.
- 533: Partition simulation state snapshot representation.

### Phase 2 — Checkpoint persistence

- 534: Checkpoint serialization.
- 535: Checkpoint deserialization.
- 536: Checkpoint schema validation.
- 537: Checkpoint integrity verification.
- 538: Atomic checkpoint file replacement.
- 539: Configurable checkpoint intervals.

### Phase 3 — Recovery execution

- 540: Resume configuration validation.
- 541: Completed task restoration.
- 542: Pending task reconstruction.
- 543: Partition state restoration where supported.
- 544: Resume execution orchestration.
- 545: Recovery progress reporting.

### Phase 4 — Verification

- 546: Checkpoint round-trip tests.
- 547: Corrupted and incompatible checkpoint tests.
- 548: Interrupted versus resumed execution equivalence tests.
- 549: Checkpoint and recovery documentation.

Important limitations:

MPJ Express may not support transparent recovery after a rank crashes.

Do not claim live MPI rank recovery unless the actual implementation supports and verifies it.

Use application-level checkpoint and restart where necessary.

If MPI state restoration is not practical, implement verified recovery for completed independent distributed tasks and document the MPI limitation.

Persist checkpoints only inside explicitly configured project-owned directories.

Never overwrite unrelated files.

## 13. STAGE S19 — PROTOCOL SECURITY AND RELIABILITY

Planned milestones: 550–569.

Priority: HIGH.

Objective:

Improve defensive reliability of CyberShield's authorized project communication channels.

### Phase 1 — Versioned protocol architecture

- 550: Protocol capability representation.
- 551: Explicit protocol version negotiation.
- 552: Version compatibility validation.
- 553: Structured protocol rejection response.
- 554: Backward-compatible protocol selection.

### Phase 2 — Defensive message validation

- 555: Bounded message length validation.
- 556: Task batch resource limits.
- 557: Truncated message detection.
- 558: Unexpected message type handling.
- 559: Invalid message sequence detection.
- 560: Duplicate task identifier rejection.

### Phase 3 — Service protection

- 561: Configurable allowed peer policy for authorized deployments.
- 562: Configurable idle session limits.
- 563: Bounded worker connection handling.
- 564: Project-owned resource exhaustion safeguards.
- 565: Structured protocol violation diagnostics.

### Phase 4 — Verification

- 566: Protocol compatibility regression tests.
- 567: Malformed input regression tests.
- 568: Resource limit and cleanup regression tests.
- 569: Protocol security and reliability documentation.

Requirements:

- Preserve the existing legacy protocol by default where practical.
- Make protocol upgrades explicit.
- Do not introduce silent incompatibility with Hamza's application.
- Do not perform unauthorized scanning or network testing.
- Use only loopback and explicitly authorized project endpoints.
- Do not introduce real attack execution.
- Do not claim authentication, confidentiality or encryption unless genuinely implemented and verified.
- An allowed peer policy is not a cryptographic authentication mechanism.

Prefer minimal, well-tested defensive improvements over unnecessary protocol complexity.

## 14. STAGE S20 — DISTRIBUTED OBSERVABILITY

Planned milestones: 570–587.

Priority: MEDIUM.

Objective:

Provide structured diagnostic and execution information that supports debugging, benchmarking and Hamza's future GUI integration.

### Phase 1 — Observability data models

- 570: Distributed execution identifier.
- 571: Structured execution event representation.
- 572: Task lifecycle event model.
- 573: Worker lifecycle event model.
- 574: MPI rank execution event model.

### Phase 2 — Execution instrumentation

- 575: Task dispatch event recording.
- 576: Task completion event recording.
- 577: Retry and reassignment event recording.
- 578: Worker session event recording.
- 579: MPI rank progress recording.
- 580: Distributed execution summary aggregation.

### Phase 3 — Diagnostic interfaces

- 581: Structured diagnostic event export.
- 582: Event filtering by execution and worker.
- 583: Per-worker timing and throughput summaries.
- 584: Rank-level workload and timing summaries.
- 585: Bounded diagnostic retention.

### Phase 4 — Verification

- 586: Observability and event consistency regression tests.
- 587: Distributed diagnostics technical documentation.

Reuse existing:

- Attempt history.
- Worker health reports.
- Execution statistics.
- Structured failures.
- Worker-local timing.
- Coordinator message timing.
- Existing result contracts.

Extend them rather than creating competing diagnostic models.

Ensure observation overhead remains measurable and reasonable.

Do not expose credentials, sensitive environment values or unrelated system information in diagnostic files.

Do not modify Hamza's GUI.

## 15. STAGE S21 — ADVANCED PERFORMANCE ANALYSIS

Planned milestones: 588–611.

Priority: HIGH.

Objective:

Extend existing benchmarks with meaningful graph-level performance experiments and improved analysis.

Existing independent workload strong and weak scaling sweeps are already implemented.

Do not recreate them unnecessarily.

### Phase 1 — Graph-level benchmarking

- 588: Partitioned graph benchmark configuration.
- 589: Sequential graph reference benchmark.
- 590: Partitioned MPI graph execution benchmark.
- 591: Graph-size benchmark sweep.
- 592: Partition-count benchmark sweep.
- 593: Defence scenario performance comparison.

### Phase 2 — Communication analysis

- 594: Boundary message count measurement.
- 595: Boundary message byte measurement.
- 596: Partition computation timing.
- 597: Partition synchronization timing.
- 598: Communication versus computation analysis.
- 599: Blocking versus non-blocking exchange comparison.

### Phase 3 — Scalability analysis

- 600: Graph-level strong scaling experiments.
- 601: Graph-level weak scaling experiments where mathematically meaningful.
- 602: Rank utilization analysis.
- 603: Partition size imbalance analysis.
- 604: Boundary-edge communication cost analysis.
- 605: Amdahl's Law comparison against measured speedup.
- 606: Karp–Flatt effective serial fraction calculation.

### Phase 4 — Verification and reporting

- 607: Performance formula boundary-condition tests.
- 608: Graph benchmark correctness verification.
- 609: Graph benchmark CSV export.
- 610: Actual local multi-rank performance experiments.
- 611: Advanced performance analysis technical documentation.

Record:

- Actual CPU and memory environment.
- Physical machine count.
- MPI rank count.
- Graph size.
- Edge count.
- Partition sizes.
- Boundary-edge count.
- Simulation steps.
- Scenario.
- Warmups.
- Measured trials.
- Computation time.
- Communication time where measurable.
- Synchronization time.
- Total execution time.
- Mean.
- Median.
- Minimum.
- Maximum.
- Standard deviation.
- Speedup.
- Efficiency.
- Correctness.

Use equivalent workloads for all comparisons.

Calculate speedup as sequential time divided by parallel time.

Calculate efficiency as speedup divided by the relevant process or rank count.

Use Karp–Flatt only where rank count and measured speedup support a meaningful calculation.

Do not claim that Amdahl's Law precisely predicts every distributed workload.

Report slower MPI performance honestly.

Do not fabricate performance improvements.

Avoid unnecessary expensive benchmark runs.

## 16. STAGE S22 — REPRODUCIBLE DISTRIBUTED EXPERIMENT MANAGEMENT

Planned milestones: 612–631.

Priority: MEDIUM.

Objective:

Provide reproducible execution configurations and structured experiment archives.

### Phase 1 — Experiment representation

- 612: Distributed experiment configuration model.
- 613: Unique experiment identifier.
- 614: Experiment workload specification.
- 615: Execution backend specification.
- 616: Experiment environment metadata.

### Phase 2 — Experiment manifests

- 617: Versioned experiment manifest format.
- 618: Manifest serialization.
- 619: Manifest parsing.
- 620: Manifest validation.
- 621: Reproducible command representation.

### Phase 3 — Experiment execution and storage

- 622: Configurable experiment execution service.
- 623: Ordered experiment batch execution.
- 624: Experiment result archive structure.
- 625: Associated benchmark CSV preservation.
- 626: Experiment replay from validated configuration.
- 627: Experiment result comparison.
- 628: Failed experiment state preservation.

### Phase 4 — Verification

- 629: Manifest round-trip and validation tests.
- 630: Reproducible experiment execution verification.
- 631: Experiment management technical documentation.

Requirements:

- Reuse existing benchmark configuration and CSV models.
- Preserve historical measurement files.
- Record actual source revision and environment information where available.
- Distinguish historical data from new experiment results.
- Prevent accidental overwrites.
- Do not include credentials or sensitive environment data.
- Use project-relative paths.
- Do not generate final academic reports.

Application-generated technical experiment data is within scope.

Final university documentation is outside scope.

## 17. STAGE S23 — ADVANCED INTEGRATION AND VERIFICATION

Planned milestones: 632–651.

Priority: CRITICAL.

Objective:

Verify the extended distributed subsystem and prepare it for Hamza's eventual unified application integration.

### Phase 1 — Integration contracts

- 632: Partitioned graph execution configuration contract.
- 633: Partitioned graph result contract.
- 634: Boundary communication metric contract.
- 635: Advanced MPI execution adapter.
- 636: Checkpoint and resume integration interface.
- 637: Structured observability integration interface.

### Phase 2 — Automated verification

- 638: Cross-backend correctness test matrix.
- 639: Sequential versus partitioned graph correctness tests.
- 640: Independent-task MPI backward compatibility tests.
- 641: Dynamic batching compatibility tests.
- 642: Protocol version compatibility tests.
- 643: Checkpoint recovery integration tests.
- 644: Advanced performance export validation.
- 645: Resource cleanup and cancellation verification.

### Phase 3 — Engineering stabilization

- 646: Complete isolated Java build verification.
- 647: Complete isolated MPJ build verification.
- 648: Extended local distributed regression verification.
- 649: Read-only Hamza integration compatibility review.
- 650: Extended technical documentation consistency review.
- 651: Updated engineering handover and final development checkpoint.

Acceptance criteria:

- Existing distributed execution remains operational.
- Existing MPI independent-task execution remains operational.
- New graph-level execution is locally verified.
- New integration interfaces are documented.
- No unauthorized changes exist on Hamza's branch.
- No physical integration has been performed.
- All implemented functionality has appropriate verification.
- Known limitations are explicitly documented.
- All legitimate engineering work has been committed.
- Remote synchronization status is accurately recorded.

Do not create a competing primary GUI.

Do not automatically merge branches.

## Third development plan

The December 9 plan was completed as 90 local commits, with a targeted check for each unit and a complete isolated regression at the final stage. The [development checkpoint](sultan-development-progress.md#third-development-plan) contains the unit-to-commit and verification ledger. The [audit reconciliation](sultan-advanced-milestone-audit.md#third-plan-reconciliation) records the revised status of the earlier findings.

| Stage | Units | Scope |
| --- | --- | --- |
| S24 | 652–661 | Experiment integrity and result validation |
| S25 | 662–671 | Step-by-step MPI correctness verification |
| S26 | 672–681 | Distributed graph checkpoint and restart |
| S27 | 682–691 | Checkpoint durability and crash recovery |
| S28 | 692–701 | Protocol robustness and service protection |
| S29 | 702–711 | MPI process lifecycle and diagnostic limits |
| S30 | 712–721 | Distributed execution observability |
| S31 | 722–731 | Performance analysis and experiment provenance |
| S32 | 732–741 | Extended verification and stabilization |

## Plan 4 scope index

| Units | Scope |
| --- | --- |
| 742–751 | Immutable arbitrary graph topologies |
| 752–761 | Graph partitioning |
| 762–771 | Arbitrary graph MPI execution |
| 772–781 | Sparse communication |
| 782–791 | Durable task deduplication |
| 792–801 | Runtime profiling |
| 802–811 | Microbenchmarks |
| 812–821 | Synthetic containment |
| 822–831 | Measured optimization |
| 832–841 | Regression and handover |

### S33 — Advanced Network Topologies

**Engineering units: 742–751**

**Priority: Critical**

Extend the existing chain-based distributed graph simulation with arbitrary synthetic graph support.

Inspect existing shared topology implementations first. Reuse compatible functionality rather than duplicating Hamza's work.

- 742: Implement an immutable arbitrary graph topology representation with validated node and edge identities.
- 743: Implement efficient sparse adjacency storage suitable for distributed graph processing.
- 744: Implement ring topology generation and connectivity verification.
- 745: Implement star topology generation and hub connectivity verification.
- 746: Implement configurable two-dimensional grid topology generation.
- 747: Implement bounded tree topology generation.
- 748: Implement seeded random synthetic graph generation with reproducible results.
- 749: Implement clustered graph generation with configurable inter-cluster connectivity.
- 750: Implement validated graph topology import and export with bounded input sizes.
- 751: Implement comprehensive topology validation and deterministic generation regression tests.

**Acceptance criteria:**

- Graph generation is reproducible.
- Invalid nodes, edges and configurations are rejected.
- Existing chain behavior remains unchanged.
- Topologies support an independent sequential simulation reference.
- No real network discovery or scanning is involved.

---

### S34 — Advanced Graph Partitioning Algorithms

**Engineering units: 752–761**

**Priority: High**

- 752: Implement a reusable arbitrary graph partition ownership model.
- 753: Implement balanced contiguous vertex partitioning for general graphs.
- 754: Implement round-robin vertex partitioning.
- 755: Implement breadth-first locality-aware graph partitioning.
- 756: Implement degree-aware partition allocation.
- 757: Implement a deterministic greedy edge-cut reduction strategy.
- 758: Implement partition boundary and neighboring-rank discovery for arbitrary topologies.
- 759: Implement partition quality metrics covering vertex imbalance, edge imbalance and cross-partition edges.
- 760: Implement a partition strategy comparison tool using equivalent synthetic graphs.
- 761: Add generated partition invariant tests and document supported partition strategies.

**Acceptance criteria:**

- Every vertex has exactly one owner.
- All original graph edges remain represented.
- Partition results are deterministic.
- Cross-partition edges are identified correctly.
- Partition quality comparisons use equivalent workloads.
- Performance claims use actual measurements.

---

### S35 — Arbitrary Graph MPI Simulation

**Engineering units: 762–771**

**Priority: Critical**

- 762: Implement an independent sequential arbitrary graph simulation reference.
- 763: Implement partition-local simulation state for arbitrary vertex ownership.
- 764: Implement arbitrary graph configuration distribution across MPI ranks.
- 765: Implement cross-partition infection-state communication planning.
- 766: Implement synchronous collective-based arbitrary graph simulation.
- 767: Implement global state reconstruction and compromised-node aggregation.
- 768: Implement arbitrary graph isolation and protection semantics.
- 769: Implement arbitrary graph convergence detection.
- 770: Implement per-step sequential versus distributed state verification.
- 771: Expose arbitrary graph execution through a compatible CLI and add live local MPI regression tests.

**Acceptance criteria:**

- Sequential and distributed results match node by node.
- Intermediate simulation states match when verification is enabled.
- Ring, star, grid, tree and other supported topologies operate correctly.
- Idle and uneven ranks remain supported.
- Original chain simulation and independent MPI execution remain operational.

Do not modify existing chain semantics to simplify arbitrary graph implementation.

---

### S36 — Distributed Communication Optimization

**Engineering units: 772–781**

**Priority: High**

- 772: Implement sparse communication plans containing only relevant neighboring ranks.
- 773: Implement aggregated boundary payloads for multiple vertices sharing the same destination rank.
- 774: Implement deadlock-safe blocking sparse boundary exchange.
- 775: Implement non-blocking sparse boundary exchange with correct request completion.
- 776: Implement reusable boundary communication buffers.
- 777: Implement optional compact boundary state encoding.
- 778: Implement change-only boundary updates with a verified initial synchronization.
- 779: Implement communication strategy selection through a validated execution configuration.
- 780: Add equivalence tests comparing full-state, sparse and change-only exchanges.
- 781: Benchmark communication strategies using equivalent verified workloads and preserve measured results.

**Acceptance criteria:**

- Optimized communication must preserve simulation correctness.
- Missing, duplicated or incorrectly ordered boundary updates are detected.
- Non-blocking buffers remain valid until requests complete.
- Logical payload reductions are measured accurately.
- No unsupported claim of actual runtime overlap is made.

---

### S37 — Durable Distributed Task Deduplication

**Engineering units: 782–791**

**Priority: High**

Extend existing retry and checkpoint functionality with optional worker-side durable result tracking.

- 782: Implement a stable distributed task identity containing execution identity and workload fingerprint.
- 783: Implement an opt-in protocol capability for durable task identities while preserving legacy compatibility.
- 784: Implement validated worker-side completed-task result storage.
- 785: Implement duplicate task detection against previously persisted results.
- 786: Implement cached response retrieval for safely repeated identical tasks.
- 787: Implement rejection of reused task identities containing contradictory workload information.
- 788: Implement durable result journal publication and restart recovery.
- 789: Implement configurable storage limits and safe retention policies.
- 790: Add live worker restart, lost-response and duplicate-request regression tests.
- 791: Verify scheduler compatibility, measure avoided recomputation and document deduplication guarantees.

**Acceptance criteria:**

- Previously persisted identical tasks can return verified results without recomputation.
- Conflicting task identities are rejected.
- Existing protocol modes continue to work.
- Storage growth remains bounded.
- Corrupted records cannot produce accepted results.
- Crash windows and retention limits are documented.

Do not claim exactly-once execution unless every necessary guarantee is genuinely implemented and verified.

---

### S38 — MPI Runtime Profiling and Instrumentation

**Engineering units: 792–801**

**Priority: Medium-High**

Address original partial milestones 516, 594 and 595 where supported.

- 792: Inspect the installed MPJ runtime and identify genuinely available profiling and instrumentation capabilities.
- 793: Implement a runtime capability report distinguishing supported and unsupported measurements.
- 794: Implement an optional instrumentation interface separating application-level counters from runtime transport observations.
- 795: Implement measured MPI operation invocation accounting.
- 796: Implement per-operation timing summaries for supported communication primitives.
- 797: Investigate and implement internal collective message measurement if an appropriate runtime interface exists.
- 798: Investigate and implement actual runtime transport byte measurement if supported.
- 799: Implement controlled experiments examining communication progress during computation.
- 800: Verify profiler compatibility, measurement integrity and instrumentation overhead.
- 801: Update the original audit statuses based on actual runtime evidence and document unsupported measurements.

**Acceptance criteria:**

- Runtime measurements are never fabricated.
- Logical payload bytes remain distinct from measured transport traffic.
- Application calls remain distinct from internal MPI messages.
- Non-blocking communication is not automatically described as actual communication/computation overlap.

If the installed MPJ runtime does not expose a required metric, record the limitation and continue. Do not manufacture an implementation or commit merely to mark a unit completed.

Do not replace the working MPI runtime solely to force these milestones to completion.

---

### S39 — Distributed Communication Microbenchmarks

**Engineering units: 802–811**

**Priority: Medium**

- 802: Implement a configurable local MPI communication benchmark harness.
- 803: Implement point-to-point round-trip latency experiments.
- 804: Implement message-size bandwidth experiments.
- 805: Implement collective broadcast performance experiments.
- 806: Implement scatter and gather performance experiments.
- 807: Implement reduction and all-reduction performance experiments.
- 808: Implement barrier synchronization overhead experiments.
- 809: Implement blocking versus non-blocking communication comparisons.
- 810: Implement latency distribution and effective bandwidth calculations with formula validation.
- 811: Execute bounded local microbenchmarks, export raw results and document actual findings.

**Acceptance criteria:**

- Every benchmark verifies transferred data.
- Warmups and measured trials are separated.
- Message sizes and rank counts are recorded.
- Latency and throughput calculations are correct.
- Local multicore results are not presented as physical network performance.
- Historical benchmark files remain unchanged.

Avoid excessive benchmark durations.

---

### S40 — Advanced Containment Scenarios

**Engineering units: 812–821**

**Priority: Medium**

Introduce additional synthetic containment experiments without changing existing defaults.

- 812: Implement configurable multiple initial compromised nodes.
- 813: Implement multiple protected-node configurations.
- 814: Implement multiple isolated-node configurations.
- 815: Implement deterministic scheduled node isolation during simulation.
- 816: Implement deterministic scheduled protection activation.
- 817: Implement reproducible seeded scenario configuration generation.
- 818: Implement per-step compromised, protected and isolated node statistics.
- 819: Implement containment effectiveness and simulated propagation reduction metrics.
- 820: Implement sequential versus MPI verification for the new scenario configurations.
- 821: Add reproducible scenario comparison experiments and technical usage documentation.

**Acceptance criteria:**

- All containment actions affect only simulated graph state.
- Existing single-node scenarios remain backward compatible.
- Scheduled actions follow explicitly documented step semantics.
- Sequential and distributed outcomes match.
- Seeded scenarios are reproducible.

Do not introduce actual malware execution, exploitation or host manipulation.

---

### S41 — Distributed Performance Optimization

**Engineering units: 822–831**

**Priority: Medium**

Use actual profiling evidence to identify bottlenecks.

- 822: Profile arbitrary graph execution and identify measurable allocation and computation overhead.
- 823: Implement reusable simulation state storage where profiling justifies it.
- 824: Implement efficient sparse frontier-based propagation preserving step semantics.
- 825: Implement optional active-vertex processing for suitable sparse workloads.
- 826: Implement compact local vertex state storage where correctness and performance justify it.
- 827: Reduce avoidable global-state reconstruction outside required verification or checkpoint boundaries.
- 828: Implement communication-aware partition strategy recommendations using measured or explicitly estimated costs.
- 829: Implement controlled comparison of optimized and baseline graph execution.
- 830: Add allocation, correctness and performance regression coverage for implemented optimizations.
- 831: Record verified optimization results, limitations and workloads where the original implementation performs better.

**Acceptance criteria:**

- Every optimization preserves sequential correctness.
- Benchmark comparisons use equivalent workloads and measurement boundaries.
- Slower implementations are reported honestly.
- Unsupported or ineffective optimizations are not presented as successful improvements.

Do not introduce unnecessary complexity solely to increase commit counts.

---

### S42 — Advanced Verification and Stabilization

**Engineering units: 832–841**

**Priority: Mandatory before handover**

- 832: Add cross-topology sequential versus MPI differential regression verification.
- 833: Add partition strategy correctness and deterministic partition quality tests.
- 834: Add communication optimization compatibility and failure-path verification.
- 835: Add durable worker deduplication and restart recovery integration verification.
- 836: Verify arbitrary graph checkpoint compatibility where supported and explicitly document unsupported configurations.
- 837: Verify runtime profiling outputs, communication benchmark calculations and historical result preservation.
- 838: Execute the complete isolated Java, TCP and MPI regression suite.
- 839: Verify compatibility against Hamza's latest available read-only application snapshot.
- 840: Reconcile all fourth-plan milestones, original partial audit findings and actual commit mappings.
- 841: Update the technical engineering handover and record the final verified local repository checkpoint.

**Acceptance criteria:**

- Existing distributed functionality remains operational.
- New graph execution modes are verified.
- Supported optimizations produce correct results.
- Existing checkpoints and archives remain usable.
- No historical benchmark evidence is overwritten.
- No unauthorized branch changes occur.
- All remaining limitations are accurately documented.

---
