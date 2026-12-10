# Sultan distributed development checkpoint

## December 8, 2026 PKT baseline

- Workspace `D:\CyberShield`, branch `sultan-distributed-mpi`.
- Starting HEAD `46999856d9be671acde4d414e55c70e8fee9c639`. Clean tree before this work.
- Local branch reachable commits 107. Sultan author-email matches 82. Fetched Sultan remote reachable commits 105 at `5a52373598e656babe68010c10b0d12e8c2af33a`.
- Hamza's fetched tip was `b42ca26b09570716b9fb4014869ea8738e674efa`. Both tips shared 25 ancestors with merge base `f056db7`. The two tips together reached 579 unique commits.
- Sultan authorized local commits and pushes. The working identity is Sultan Majeed, `247187@students.au.edu.pk`.
- Windows PowerShell 5.1, Microsoft OpenJDK and javac 25.0.4.1, MPJ Express 0.44 with `mpj.jar` present. Current shell reports 12 logical processors.
- Fresh core, test and MPJ compilation passed. Current Java runs passed three containment checks, five coordinator retry cases, and four distributed batch cases.
- The roadmap checkpoint commit `b506349` and the two preceding local feature commits were pushed to Sultan's remote branch.
- The isolated build passed the worker timeout (18), coordinator timeout (26), and persistent worker (35) checks. Local MPJ runs passed blocking and non-blocking point-to-point, three-rank collectives, and a two-task batch with five ranks. The three-rank benchmark verified all 12 tasks and exported six measurement rows.
- The original distributed backend passed local engineering verification. The manual integration handover covers user-owned physical work. The advanced extension is tracked below.

| Milestone | Description | Status | Supporting commit | Verification |
| --- | --- | --- | --- | --- |
| 103 | Distributed execution options | PREVIOUSLY SATISFIED | `c6a5b18` | API options applied by the passing batch cases |
| 104 | Resolved worker endpoint representation | PREVIOUSLY SATISFIED | `c6a5b18` | Batch cases use configured loopback endpoints |
| 105–106 | Endpoint address and port validation | PREVIOUSLY SATISFIED | `8d6c9dd`, `c6a5b18` | Resolved endpoints and nonzero ports enforced in source. Explicit boundary checks tracked under 119 |
| 107 | Structured distributed execution request | COMPLETED | `e708b72` | Fresh compilation and a loopback case verified defensive copies and input-ordered results. Pushed at 109 reachable commits, 84 Sultan author-email matches |
| 108–110 | Structured task result, status and diagnostic | PREVIOUSLY SATISFIED | `c6a5b18` | Batch cases verify successful, invalid, exhausted and transport outcomes |
| 111, 120 | Sequential reference adapter and targeted verification | COMPLETED | `b85a601` | Fresh compilation and a check of known totals across four chain workloads. Pushed at 110 reachable commits, 85 Sultan author-email matches |
| 112–115 | Chain scenario, workload model and bounds, and expected result | PREVIOUSLY SATISFIED | `c6a5b18` | Task records represent the scenario and apply size, step and scenario bounds. The coordinator validates known chain totals |
| 116–117 | Local/remote comparison and consistency checks | PREVIOUSLY SATISFIED | `c6a5b18` | Batch regression checks known ordered totals and rejects incorrect in-range responses. The fixed coordinator also compares each worker result with its local reference |
| 118 | Execution and workload configuration regressions | COMPLETED | `eadb9d6` | Task, timeout and retry boundaries passed. Pushed at 111 reachable commits, 86 Sultan author-email matches |
| 119 | Worker endpoint validation regressions | COMPLETED | `0c23962` | Boundary ports, unresolved and duplicate endpoints, and the worker-count limit passed. Pushed at 112 reachable commits, 87 Sultan author-email matches |
| 121 | Result consistency regressions | COMPLETED | `d25a03a` | Sequential reference and worker totals match. Propagation and protection boundaries passed for odd and even chains. Pushed at 113 reachable commits, 88 Sultan author-email matches |
| 122, 124 | Architecture dependency review and foundation verification | COMPLETED | `d25a03a` (verified source) | Fresh Java compilation, no MPI dependency for TCP. Real persistent loopback worker returned 100, 1 and 50 and logged three successful sessions before exiting with code 0 |
| 123 | Architecture usage documentation | COMPLETED | `60a9ce0` | Recorded the dependency review and local reproduction commands. Pushed at 114 reachable commits, 89 Sultan author-email matches |
| 125 | Structured worker task message | COMPLETED | `60287ca` | Real worker session suite passed 35 checks and the batch cases passed. Pushed at 115 reachable commits, 90 Sultan author-email matches |
| 126–128 | Session-scoped task IDs, task count and workload bounds | PREVIOUSLY SATISFIED | `d5b66bd` | Worker enforces consecutive IDs and 1–100 tasks per session. Configuration and legacy worker suites passed |
| 129 | Shared binary task encoder | COMPLETED | `627c4c6` | Both coordinator paths use the typed encoder. The retry and batch fixtures accepted the current wire format. Pushed at 116 reachable commits, 91 Sultan author-email matches |
| 130 | Validated binary task decoder | COMPLETED | `2a80b7f` | The real worker decoded existing protocol clients and all 35 persistent session checks passed. Pushed at 117 reachable commits, 92 Sultan author-email matches |
| 131–132 | Structured worker response and binary encoding | COMPLETED | `1d27b06` | Response and its serializer share one worker call site. A model-only commit would add no independent behavior. All 35 persistent session checks passed. Pushed at 118 reachable commits, 93 Sultan author-email matches |
| 133 | Shared response decoder | COMPLETED | `eb0e17a` | Containment, coordinator retry and batch cases passed. Pushed at 119 reachable commits, 94 Sultan author-email matches |
| 134–142 | Response ID validation, socket options, lifecycle, transport, and endpoint diagnostics | PREVIOUSLY SATISFIED | `d5b66bd`, `4698a78`, `ac79159`, `c6a5b18` | Timeouts, interruption cleanup, transport retries, malformed IDs and invalid totals covered by current Java and PowerShell checks |
| 143–144 | Wire compatibility and bounded messages | PREVIOUSLY SATISFIED | `d5b66bd`, `2a80b7f` | Existing sessions use a bounded task count followed by fixed-size records. Compatibility checks continue in S2 phase 3 |
| 145 | Task encoding regression | COMPLETED | `b13b53b` | Exact legacy bytes and task decoding passed. Pushed at 120 reachable commits, 95 Sultan author-email matches |
| 146 | Response decoding regression | COMPLETED | `ce4da99` | Legacy response decode and exact re-encoding passed. Pushed at 121 reachable commits, 96 Sultan author-email matches |
| 147 | Invalid message regressions | COMPLETED | `b1ebc6d` | Truncated request, invalid workload and mismatched response ID checks passed. Pushed at 122 reachable commits, 97 Sultan author-email matches |
| 148–149 | Loopback round trip and wire compatibility | COMPLETED | `b1ebc6d` (verified source) | Real coordinator and worker exchanged three tasks over one connection. The worker and coordinator timeout suites and the persistent worker suite passed all 79 checks. Legacy fixed bytes passed in the Java protocol suite |
| 150 | Socket protocol technical documentation | COMPLETED | `7ec4c11` | Documented the verified wire format and runnable local example. Pushed at 123 reachable commits, 98 Sultan author-email matches |
| 151 | Structured worker configuration | COMPLETED | `a679fa6` | The worker's normal entry point uses the configuration record. All 35 persistent and 18 worker timeout checks passed. Pushed at 124 reachable commits, 99 Sultan author-email matches |
| 152–156 | Bind address, port, timeout, limit and command validation | PREVIOUSLY SATISFIED | `8d6c9dd`, `db28763`, `14dc203` | Kept existing argument order and defaults. The existing invalid timeout and session limit tests pass |
| 157–164 | Socket server, independent sessions and simulation messages | PREVIOUSLY SATISFIED | `d5b66bd`, `14dc203`, `60287ca` | One real session handled three tasks with correct totals. The persistent suite completed three sessions on one worker |
| 165–173, 175–177 | Worker timeouts, session recovery, counters, exit status and compatibility | PREVIOUSLY SATISFIED | `db28763`, `14dc203`, `b9daa88` | Persistent and worker timeout tests cover recovery after timeout, successful and failed counters, exit codes and single-session defaults |
| 174 | Structured worker configuration regression | COMPLETED | `0349a79` | Valid settings and invalid bind endpoints, timeouts, and session limits passed. Pushed at 125 reachable commits, 100 Sultan author-email matches |
| 178 | Worker infrastructure documentation | COMPLETED | `e94f73a` | Documented worker settings and the new regression command. Pushed at 126 reachable commits, 101 Sultan author-email matches |
| 179–185 | Coordinator request, endpoints, and option validation | PREVIOUSLY SATISFIED | `d91df94`, `4698a78`, `e708b72` | The fixed CLI and structured batch API validate endpoint collections and options. API validation and coordinator timeout checks pass |
| 186–194 | Concurrent dispatch, local reference, aggregation and result verification | PREVIOUSLY SATISFIED | `8c138f0`, `c6a5b18`, `b85a601` | Fixed three-worker execution passed. The dynamic API returns ordered outcomes and worker statistics |
| 195–202, 204–205 | Connection failures, partial outcomes, interruption and exit status | PREVIOUSLY SATISFIED | `4698a78`, `ac79159`, `c6a5b18` | The timeout suite exercises a silent worker alongside two successful workers. Batch regressions cover interruption, response validation, worker loss and partial outcomes |
| 203 | Coordinator command-line validation regression | COMPLETED | `f1d5059` | Coordinator suite passed all 32 checks, including six assertions for three invalid endpoint configurations. Pushed at 127 reachable commits, 102 Sultan author-email matches |
| 206 | Coordinator architecture documentation | COMPLETED | `e6e58a1` | Documented fixed and dynamic execution contracts, interruption and failure handling. Pushed at 128 reachable commits, 103 Sultan author-email matches |
| 207–212 | MPJ environment, dependencies, rank checks and communicator size | PREVIOUSLY SATISFIED | `04bfdd5`, `5d76bdf`, `bc79e30` | Built against MPJ Express 0.44 and exercised the validated launcher in local multicore mode |
| 213–218 | Blocking point-to-point task exchange | PREVIOUSLY SATISFIED | `8a4af69`, `53a54c4` | Real two-rank task exchange matched the local 50-computer result |
| 219–222 | Configuration broadcast, offsets, scatter and gather | PREVIOUSLY SATISFIED | `ce6add2`, `e5750ce`, `4699985` | Three-rank fixed collectives and a five-rank batch with idle ranks reported verified results |
| 223 | Batch result reduction | COMPLETED | `0227d6e` | Four one-, three- and five-rank runs verified aggregate totals of 151, 604, 9 and 12, including idle ranks and zero steps. Pushed at 129 reachable commits, 104 Sultan author-email matches |
| 224–231 | Collective synchronization, verification, batches, idle ranks, non-blocking communication and launcher failure reporting | PREVIOUSLY SATISFIED | `bc79e30`, `e5750ce`, `5a52373`, `26b67b6`, `4699985` | Verified local batch and point-to-point runs through the launcher. Advanced protocol and workload checks continue in S5 phase 5 |
| 232 | Rank configuration regressions | COMPLETED | `5416b7f` | Bounded launcher tests passed for two valid ranks and two invalid rank configurations. Pushed at 130 reachable commits, 105 Sultan author-email matches |
| 233 | Point-to-point regression | COMPLETED | `0e1d5e6` | Both blocking and non-blocking runs returned task ID 1 and matching 50-computer totals. Pushed at 131 reachable commits, 106 Sultan author-email matches |
| 234–235 | Collective regressions and local multi-rank verification | COMPLETED | `c15d494` | Nine bounded launcher cases passed. A separate four-rank run verified all three worker totals. Pushed at 132 reachable commits, 107 Sultan author-email matches |
| 236 | MPJ architecture and execution documentation | COMPLETED | `fb52a9f` | Documented the reduction, current batch options and regression suite. Pushed at 133 reachable commits, 108 Sultan author-email matches |
| 237–241 | Workload, independent tasks, batches, task IDs and validation | PREVIOUSLY SATISFIED | `c6a5b18`, `e5750ce`, `e708b72` | TCP request snapshots and MPJ IDs preserve workload order. Both entry points validate workload bounds |
| 242 | Shared deterministic chain workloads | COMPLETED | `f13e5b0` | Fresh Java and MPJ builds and all nine MPJ launcher cases passed using the shared scenario generator. Pushed at 134 reachable commits, 109 Sultan author-email matches |
| 243–245, 247–250 | Balanced/counted contiguous rank partitions, endpoint assignment, remainder and idle ranks | PREVIOUSLY SATISFIED | `8c138f0`, `e5750ce`, `c15d494` | Fixed workers receive their assigned scenarios. Balanced and uneven MPJ counts preserve all tasks; the launcher verified five ranks with two tasks |
| 246 | Round-robin rank partitioning | COMPLETED | `b9aff3d` | Five ranks verified a 12-task round-robin workload with a reduced total of 52. The launcher rejected an invalid partition option. Pushed at 135 reachable commits, 110 Sultan author-email matches |
| 251–256 | Batch requests, serialization, result collection | PREVIOUSLY SATISFIED | `d5b66bd`, `e5750ce`, `2a80b7f`, `eb0e17a` | Real TCP multi-task and MPI batch executions verify the wire and rank buffer formats |
| 257–258 | Missing and duplicate MPI results | COMPLETED | `9845c2d` | One ID validation pass handles both failure cases before ordering results. The parser probe and local MPJ suite passed. Pushed at 136 reachable commits, 111 Sultan author-email matches |
| 259 | Balanced contiguous partitioning regression | COMPLETED | `d960041` | Three ranks each processed four tasks, producing the verified sum 604. Pushed at 137 reachable commits, 112 Sultan author-email matches |
| 260–261 | Uneven allocation and small workloads | PREVIOUSLY SATISFIED | `c15d494` | Five-rank runs cover excess ranks and 12-task remainders; the three-rank fixed case covers zero steps |
| 262 | MPI batch message regressions | COMPLETED | `076955c` | Source-level checks pass for workload order and incomplete, missing, duplicate, out-of-range and misplaced results. Pushed at 138 reachable commits, 113 Sultan author-email matches |
| 263 | Workload consistency across allocation policies | COMPLETED | `147e7e3` | Contiguous and round-robin execution both reported 604 across the same 12 tasks. All 11 launcher cases passed. Pushed at 139 reachable commits, 114 Sultan author-email matches |
| 264 | Messaging and partitioning documentation | COMPLETED | `a598905` | Documented both policies, MPI result ordering, and commands for launch and parser tests. Pushed at 140 reachable commits, 115 Sultan author-email matches |
| 266, 271, 275 | Configurable static contiguous worker scheduling | COMPLETED | `52753a5` | Configuration, allocation and execution share one entry point. The static and dynamic loopback cases matched the local reference. Pushed at 141 reachable commits, 116 Sultan author-email matches |
| 272 | Round-robin TCP scheduling | COMPLETED | `e90f1e7` | Two loopback workers processed alternating tasks and matched all sequential totals. Pushed at 142 reachable commits, 117 Sultan author-email matches |
| 265, 268–270, 277–286, 288–290 | Dynamic TCP scheduling, worker allocation, states, load selection and regressions | PREVIOUSLY SATISFIED | `c6a5b18` | The work-conserving policy dispatches only to idle endpoints, which have the minimum active load. The regression verifies that a faster available worker receives additional work |
| 267, 273 | Worker capacity representation and weighted allocation | COMPLETED | `db7e20a` | Verified a 3:1 task split for configured capacity weights 2:1, with unchanged simulation totals. Pushed at 143 reachable commits, 118 Sultan author-email matches |
| 274, 276 | Static assignment validation and regressions | COMPLETED | `532b3ad` | Zero capacity is rejected. A failed static assignment yielded one terminal failure and redistributed unstarted tasks without using a retry. Pushed at 144 reachable commits, 119 Sultan author-email matches |
| 287, 291 | Completed-task imbalance and static/dynamic verification | COMPLETED | `42b232a` | All tested policies returned identical sequential totals. Static assignment showed zero completed-task spread and the delayed dynamic fixture showed a spread of two. Pushed at 145 reachable commits, 120 Sultan author-email matches |
| 292 | Worker scheduling documentation | COMPLETED | `9f78ebc` | Documented weighted, static and dynamic policies, recovery and reporting. Pushed at 146 reachable commits, 121 Sultan author-email matches |
| 293, 297 | Observed availability and last successful request | COMPLETED | `d3d3b56` | The scheduler records status and success time from completed requests. The reassignment case verified both failed and healthy worker observations. Pushed at 147 reachable commits, 122 Sultan author-email matches |
| 295–296, 298 | Endpoint registration, status collection and diagnostics | PREVIOUSLY SATISFIED | `e708b72`, `c6a5b18` | Explicitly configured endpoints and immutable report records already carry the latest observed result and task diagnostics |
| 294, 299–304 | Worker lifecycle and versioned health protocol | COMPLETED | `1551922` | A real worker reported ready and busy on a separate configured port. Multiple observations preserved its single simulation session and it closed both ports after a verified task. All 53 existing worker checks passed. Pushed at 148 reachable commits, 123 Sultan author-email matches |
| 305–311 | Monitoring refresh, counts, diagnostics and recovery | COMPLETED | `f241847` | A live worker became available after a failed observation, and removal preserved its last successful response. Pushed at 149 reachable commits, 124 Sultan author-email matches |
| 312 | Worker monitoring regressions | COMPLETED | `5ec24f8` | Loopback cases verified version rejection, timeout, recovery, counts and last-response history. Pushed at 150 reachable commits, 125 Sultan author-email matches |
| 313 | Monitoring and simulation compatibility | COMPLETED | `2a9351b` | A real worker reported ready and busy, processed one verified simulation and shut down both connections without changing its session limit. Pushed at 151 reachable commits, 126 Sultan author-email matches |
| 314 | Health monitoring documentation | COMPLETED | `749a745` | Documented how to configure separate health ports and use the monitoring API. Pushed at 152 reachable commits, 127 Sultan author-email matches |
| 315–320 | Structured transport, timeout, protocol and result classification | COMPLETED | `bdf3dc0` | The batch report distinguishes connection closure from result mismatch. The coordinator passed all 32 timeout/configuration checks. Pushed at 153 reachable commits, 128 Sultan author-email matches |
| 321–322, 324–328 | Retry options, limit, fresh connections, diagnostics and recovery | PREVIOUSLY SATISFIED | `ac79159`, `c6a5b18` | Five fixed retry cases and the dynamic reassignment scenario pass with unchanged defaults |
| 323, 329 | Validated and interruptible fixed-coordinator retry delay | COMPLETED | `bc68f7f` | Negative CLI delay returned code 2. An interrupted delay cancelled the next attempt and preserved interruption. Pushed at 154 reachable commits, 129 Sultan author-email matches |
| 331–339, 343 | Failed task tracking, safe reassignment and unique terminal results | PREVIOUSLY SATISFIED | `c6a5b18`, `532b3ad` | On transport failure the batch reassigns eligible independent tasks to a healthy worker. Tests verify bounded attempts, input order, one callback per task and recovery of unstarted tasks |
| 330, 341–342, 344 | Bounded coordinator retry and terminal responses | PREVIOUSLY SATISFIED | `ac79159` | Five retry cases passed on the current sources |
| 340 | Recovery statistics and attempt history | COMPLETED | `a8272b3` | A successful reassignment retained the first attempt's endpoint and diagnostic classification. Pushed at 155 reachable commits, 130 Sultan author-email matches |
| 345 | Distributed recovery regression verification | COMPLETED | `a8272b3` (verified source) | Fresh Java suites passed, including six retry checks and 11 batch check groups. All 85 PowerShell reliability checks passed across the worker, coordinator and persistent worker suites |
| 346 | Retry and recovery documentation | COMPLETED | `26132d8` | Documented retry delay, bounded behavior and attempt history. Pushed at 156 reachable commits, 131 Sultan author-email matches |
| 347–350, 352–354, 356, 359–361 | Verified TCP benchmark configuration, trial timing and metrics report | COMPLETED | `440c392` | A real worker completed one warmup and two measured trials, producing 12 verified requests and both trial orders. Pushed at 157 reachable commits, 132 Sultan author-email matches |
| 351, 357, 371 | MPJ rank selection, execution timing and benchmark export | PREVIOUSLY SATISFIED | `e6631fc` and its benchmark dependencies | A three-rank benchmark verified all 12 task totals and exported six measurement rows |
| 355 | Worker-local simulation timing | COMPLETED | `1c598ed` | Opt-in timing logged computation on an actual worker while the benchmark verified 12 responses. Pushed at 158 reachable commits, 133 Sultan author-email matches |
| 358 | Coordinator TCP message boundary timings | COMPLETED | `fb47dbd` | Loopback tests checked connect, request write and response read timing against total request duration. Pushed at 159 reachable commits, 134 Sultan author-email matches |
| 362–369 | Timing distributions, speedup, efficiency, throughput and load spread | COMPLETED | `360a5a8` | Known inputs verified minimum, maximum, mean, median, standard deviation and ratios. Pushed at 160 reachable commits, 135 Sultan author-email matches |
| 370 | Socket benchmark CSV export | COMPLETED | `055a0d6` | A live benchmark exported two paired trials. A second write to the same destination preserved the existing file. Pushed at 161 reachable commits, 136 Sultan author-email matches |
| 372 | Benchmark calculation and export regressions | COMPLETED | `51239b1` | Known samples verified timings, ratios, CSV metadata, retry cost fields, and preservation of existing measurements. Pushed at 162 reachable commits, 137 Sultan author-email matches |
| 373 | Local distributed benchmark | COMPLETED | `8a1df11` | One and two real worker JVMs each verified two warmup and five measured pairs. Both CSVs contain five measured rows. Pushed at 163 reachable commits, 138 Sultan author-email matches |
| 374 | Socket performance documentation | COMPLETED | `d3c4d7a` | Recorded verified timings, environment, timing boundaries and run commands. Pushed at 164 reachable commits, 139 Sultan author-email matches |
| 375–384, 386–388 | Configurable workload, endpoint validation and resource limits | PREVIOUSLY SATISFIED | `e708b72`, `f13e5b0`, `52753a5`, `14dc203`, `fb47dbd` | The scheduler limits each worker to one active request. Workload and endpoint counts are validated, workers reuse processes between sessions, and attempt timings and cancellation expose connection costs and cleanup |
| 385 | Combine several dynamic tasks per connection | COMPLETED | `e259f84` and batching measurement commit | Prefix, replay, invalid response and cancellation regressions passed. Equivalent loopback trials used 12 versus 3 connections per workload |
| 389, 391–396 | TCP worker and workload sweeps, strong and weak scaling, and CSV summaries | COMPLETED | `b90deda` | Strong sweeps used one, two and four workers for two workloads. A weak sweep increased tasks with the worker count. All eight cases verified locally. Pushed at 165 reachable commits, 140 Sultan author-email matches |
| 390 | MPI rank-count benchmark sweep | COMPLETED | `2181498` | The one-, three- and five-rank runs verified 12 tasks in every run and exported six measured rows each. Pushed at 166 reachable commits, 141 Sultan author-email matches |
| 397–399 | Variable worker counts and larger local workload verification | COMPLETED | `dde2818` | One-, two- and four-worker sweeps verified locally. A separate four-worker, 24-task run verified one warmup and two measured trials at 300 computers and 299 steps. Pushed at 167 reachable commits, 142 Sultan author-email matches |
| 400 | Scalability documentation | COMPLETED | `dada41c` | Documented local TCP and MPJ sweeps, ratios and the measured workload boundaries. Pushed at 168 reachable commits, 143 Sultan author-email matches |
| 401–413 | Swing contracts, TCP configuration, worker startup, progress and structured errors | PREVIOUSLY SATISFIED | `e708b72`, `d3d3b56`, `f241847`, `a8272b3` | Hamza's read-only branch at `b42ca26` already launches the fixed coordinator and managed workers. The reusable batch, monitor and benchmark APIs expose options, progress, cancellation, timing and failure categories |
| 414–416 | Existing MPJ discovery, launch settings and process execution for the dashboard | PREVIOUSLY SATISFIED | `b42ca26` on Hamza's branch | Hamza's compiled read-only snapshot passed `DistributedIntegrationChecks --mpi` against the current Sultan output. A configurable Sultan adapter will consume the new structured results |
| 417–418 | Versioned structured MPJ batch output and parser | COMPLETED | `27541bf` | Five ranks emitted an independently verified two-task batch, including the round-robin flag and aggregate 9. The 11 launcher checks and Hamza's default integration passed. Pushed at 169 reachable commits, 144 Sultan author-email matches |
| 419 | Configurable Java MPI process and error adapter | COMPLETED | `6391d85` | The Java process adapter verified a real five-rank batch and reported expiry of a deliberately short process timeout. Pushed at 170 reachable commits, 145 Sultan author-email matches |
| 420 | Dashboard TCP integration test | PREVIOUSLY SATISFIED | `b42ca26` on Hamza's branch | Hamza's isolated integration test passed against the current worker and coordinator, and Sultan's Java loopback checks cover the configurable batch API |
| 421–422 | Configurable MPJ adapter and result contract verification | COMPLETED | `d6ed14e` | The adapter matched the shared sequential workload, streamed complete diagnostics and rejected incomplete or timed-out runs. TCP and MPI CSV field mappings were confirmed against the recorded trial data. Pushed at 171 reachable commits, 146 Sultan author-email matches |
| 423 | Application integration contract documentation | COMPLETED | `fe8de00` | Documented the existing Swing process path and configurable Java APIs. Pushed at 172 reachable commits, 147 Sultan author-email matches |
| 424, 426–427, 429 | Build configuration, MPJ dependency validation and error reporting | PREVIOUSLY SATISFIED | `04bfdd5` | The full PowerShell build validates the JDK, MPJ jars and separate core/MPJ outputs |
| 425, 428 | Core-only and isolated Java/MPJ builds | COMPLETED | `b9fbd00` | Core-only build passed without MPJ. Full build and a five-rank launch passed with spaces in the output path. Pushed at 173 reachable commits, 148 Sultan author-email matches |
| 431, 435–436, 440 | Managed loopback workers, MPI and benchmark launchers, and scoped cleanup | PREVIOUSLY SATISFIED | `5d76bdf`, `b90deda`, `2181498` | Existing launchers and sweep scripts start and clean up only their owned processes |
| 430, 432–434 | Worker, coordinator and managed socket demo launch | COMPLETED | `9a1ed71` | Demo returned 100, 1 and 50. The worker and coordinator wrappers preserve Java's configuration error exit code. Pushed at 174 reachable commits, 149 Sultan author-email matches |
| 437–439, 441–442 | Combined build and regression workflow | COMPLETED | `e6fed58` | A fresh full run and an independent core-only run passed. Successful scratch cleanup and the artifact retention option were exercised. Pushed at 175 reachable commits, 150 Sultan author-email matches |
| 443 | Automation technical usage | COMPLETED | `2011aa0` | Documented isolated output, launchers and the combined verifier. Pushed at 176 reachable commits, 151 Sultan author-email matches |
| 444–462 | Final socket, scheduling, MPI, benchmark and application regressions | COMPLETED | `2011aa0` (verified source) | All 85 PowerShell reliability checks, all 11 bounded MPJ cases, Java suites, managed socket demo and Hamza's read-only integration check passed on fresh builds |
| 463, 464–469, 479 | Final verification summary and dependency, interface and schema review | COMPLETED | `917c66e` | Captured local evidence for the verified source and confirmed both branch tips, MPJ and Java dependencies, timing fields and Hamza's process contracts. Pushed at 177 reachable commits, 152 Sultan author-email matches |
| 470–476, 480–481 | Physical setup, troubleshooting, documentation and handover | COMPLETED | Handover commit | Local instructions match the tested launchers. Physical commands, bench settings and remaining checks are in the [manual integration handover](sultan-manual-integration-handover.md) |
| 477–478 | Physical socket and MPI verification | USER RESPONSIBILITY | — | Scheduled for manual integration on December 10 |

Physical checks remain with the project members.

## Advanced extension checkpoint

The [December 9 completion audit](sultan-advanced-development-audit.md) and its
[milestone matrix](sultan-advanced-milestone-audit.md) supersede the historical
grouped completion claims below. The grouped entries retain the original
implementation and handover record.

- Verified starting revision `236374b6a452e097f9bf5a7f6ed3a6636a14a739`, synchronized with origin on `sultan-distributed-mpi`.
- Starting counts were 178 reachable branch commits, 153 matching Sultan's authorized author email, and 650 unique across both development tips.
- Milestone 385's implementation was pushed at `e259f84`, with 180 branch commits and 155 Sultan-authored commits. Batching tests and verified connection savings are recorded above.
- Milestone 385's measurement and documentation commit `6a6ed2d` was pushed with 181 branch commits and 156 Sultan-authored commits. The unchanged baseline passed all 85 PowerShell checks and the MPJ suite before development resumed.
- S16 passed local verification. S17 starts with boundary message allocation and exchange strategies. Milestones 477–478 retain their user-owned status.

| Advanced milestone | Status | Supporting revision | Verification |
| --- | --- | --- | --- |
| 482–493, 501 | COMPLETED | `d4fc843` | Contiguous ownership, uneven blocks, excess ranks, global/local IDs, and symmetric boundary edges passed across 60 configurations |
| 494–500 | COMPLETED | `1ecd81f` | One synthetic chain ran across MPI ranks. Rank-local propagation, final per-node verification and global reduction passed on one, three and five ranks. Pushed with 183 branch commits and 158 Sultan-authored commits |
| 502–505 | COMPLETED | Graph verification and guide commit | 17 bounded launcher cases passed, including uneven and idle partitions, boundary propagation, zero steps, isolation and protection |
| 506–522 | COMPLETED | `e96c8b2` | Versioned step payloads, reusable boundary buffers, neighbour exchange, and optional collective convergence passed on five local ranks |
| 523–527 | COMPLETED | Boundary verification and comparison commit | 22 bounded launcher cases passed. Twelve measured five-rank trials across three modes independently verified all 101 node states |
| 528–532, 534–542, 544–549 | COMPLETED | Independent checkpoint and restart commit | Fresh core and 85 PowerShell cases passed. An interrupted batch resumed with replacement endpoints and batching, replaying only four unfinished tasks. Tests rejected corruption, unknown schema, changed workload order, and an existing unrelated file |
| 533, 543 | DEFERRED | [Checkpoint guide](distributed-checkpoints.md) | The verified fallback restarts independent TCP tasks. Graph snapshot and restore require rank-wide snapshot coordination and a fresh MPJ job |
| 550–569 | COMPLETED | Versioned worker protocol commit | Exact legacy wire tests and framed negotiation/decoder cases passed. A real loopback worker completed both modes and preserved health lifecycle, while a second worker refused an out-of-list peer. All 85 PowerShell reliability checks passed |
| 570–573, 575–578, 580–583, 585–587 | COMPLETED (TCP) | Scheduler diagnostics commit | Observed prefix recovery, attempt and reassignment consistency, bounded retention, CSV preservation and cancellation. Fresh core and all 85 PowerShell checks passed |
| 574, 579, 584, 594–597, 632–635, 637 | COMPLETED | Verified MPI graph adapter and rank metrics commit | Full isolated suite passed with 22 bounded MPI launches and both adapters. Verified rank payload totals, idle ranks, duplicate rank rejection, streamed output and process deadline |
| 588–593, 598–611 | COMPLETED | Graph benchmark and local experiment commit | Nine verified cases, each with one warmup and three measured trials. Sweeps covered strong and weak scaling, uneven blocks, all exchange modes and protection. Deadline, export preservation and formula boundary checks passed |
| 612–631 | COMPLETED | Reproducible experiment archive commit | Mixed graph and framed TCP cases ran in order, replayed under a new ID, and compared from preserved CSVs. Invalid manifests, external paths, duplicate archives and failed-case records were verified in the full isolated suite |
| 636, 638–649 | COMPLETED | Cross-backend verification commit and archived fresh builds | Same workloads matched across sequential, legacy/framed TCP, independent MPI and partitioned MPI. Cancellation closed the live MPJ child. The fresh full suite passed, and a read-only snapshot of Hamza `b42ca26` passed its existing TCP and MPI integration checks |
| 650–651 | COMPLETED | Advanced handover and checkpoint commit | Validated command examples, documentation links, evidence, author identity and local/remote synchronization |

### Advanced local engineering handover

The verified engineering revision is `21cbe6c8cfd54196e693a563aae16befaf0fc2e8`. It was pushed to `origin/sultan-distributed-mpi`. It had 193 reachable commits, 168 attributed to Sultan and 665 unique commits with Hamza's `b42ca26`. The extension created 15 commits through the engineering revision and one additional handover commit. The working tree was clean at the engineering revision.

- Milestone 385 is complete. The original roadmap now records 173 completed milestones, 204 previously satisfied milestones, and the two user-owned physical milestones 477 and 478.
- The extended roadmap has 168 completed milestones and two deferred milestones out of 170. Milestones 533 and 543 cover MPI graph state persistence and restart. The verified fallback restores independent TCP task results. No local engineering milestone remains blocked.
- Fresh Java and MPJ builds passed. The full suite passed nine core Java regression suites, all 85 PowerShell worker/coordinator checks, 22 bounded MPJ launcher cases, both Java adapters, experiment replay/comparison, the cross-backend verification, the MPJ result and partition suites, and live cancellation cleanup. The separately compiled read-only Hamza snapshot passed its TCP and 1-, 3-, 5- and 12-rank MPI integration checks.
- Benchmark evidence includes ten batching trials, twelve boundary exchange trials and 27 verified graph trials. The 12-task batching comparison reduced established connections from 12 to 3 per trial. At four ranks, the 96-node comparison measured mean propagation times of 493.941 ms non-blocking, 511.061 ms blocking, and 1,005.864 ms collective. Each MPI process took longer end to end than its sequential reference.
- The source is ready for the agreed local interfaces. The project members own physical verification, final branch integration, evidence and submission. The exact settings and commands are in the [manual handover](sultan-manual-integration-handover.md).

## December 9, 2026 PKT completion audit

Audited `194dec5e851b8e5894211c8955a3eaf958541c36`, directly verified as the
remote tip of `origin/sultan-distributed-mpi`. The branch contains 194
reachable commits, 169 matching Sultan's author email, and 666 unique
commits across the Sultan and Hamza branch tips. The advanced range
contains 16 existing commits. The audit staged and committed zero
changes. The audit report, milestone matrix and this checkpoint are
local working-tree changes.

- **151 completed, 4 previously satisfied, 13 partially implemented, and 2 deferred.** Zero milestones are blocked or classified as not implemented. Previously satisfied items are 556, 559, 560 and 562. Partial items are 516, 518, 564, 574, 575, 579, 585, 594, 595, 602, 604, 627 and 650. Deferred items are 533 and 543. Milestone 385 remains complete.
- The fresh full suite passed. Additional audit probes checked a real cross-partition transition and boundary defence in all three MPI modes, restarted an independent TCP batch across separate JVMs and real workers, reran Hamza's isolated compatibility suite, and recomputed performance formulas from the archived trial data.
- The experiment comparator accepted contradictory workload metadata in a scratch copy of a CSV. MPI also has terminal rank measurements only. Its message and byte totals are calculated application payloads, and measured runtime overlap remains open.
- Separate future engineering responsibilities include verified result identity, step-level consistency, durable MPI snapshots and restart, worker safeguards, and bounded rank observability. The earlier commit groups for these distinct responsibilities were too broad in several places. The audit preserves the existing history.
- Physical checks, final integration, evidence and submission remain user-owned. The audit ends at this checkpoint.

See the [full audit and commit ledger](sultan-advanced-development-audit.md)
and [remaining requirements by milestone](sultan-advanced-milestone-audit.md).

## Third development plan

Baseline `194dec5e851b8e5894211c8955a3eaf958541c36` had 194 reachable commits, 169 attributed to Sultan and 666 unique commits with Hamza. All new commits are local under the third-plan instructions.

| Unit | Local commit | Verification |
| --- | --- | --- |
| 652 | `f3de5e70ffe6539f74f04a427a1ce81e2a1a0b83` | Fresh Java and MPJ build and mixed live archive/replay checks passed |
| 653 | `eb47bdbbf190a5d0350763a1720f51460bb4f7bb` | Fresh build, socket export and live framed archive/replay passed |
| 654 | `227c5d21d79db9f0c5f22f31869e24ebdfa76650` | Live archive checks rejected duplicate, missing and out-of-range trials and duplicate execution UUIDs |
| 655 | `2f452070b0f47f45413bc6800fcae7c660e185b4` | Live archive accepted complete journals and rejected failed, missing and extra terminal records |
| 656 | `a8aa4e5190722ee11cb930a74f906f7b16bfacd7` | Live archive and replay passed with verified fingerprints and rejected changed CSV timings, commands and archive identity |
| 657 | `b50630d3c9ca339e1b931ffc888856ee0b686f24` | Verified compatible MPI and TCP deployment variants, incompatible graph scenarios and cross-backend rejection; mixed replay passed |
| 658 | `158eda6678815f748f323d86f2bc425395b8d3ad` | Real graph archive mutations for computers 11 to 999, partition sizes and compromised total were rejected |
| 659 | `73d767919346e8561437c5c0c11dee79f1511fe3` | Live archive rejected changed TCP ordering, scheduling, protocol, ports and workload; equivalent alternate backend settings compared successfully |
| 660 | `6b78889e8ff05caecaf851c73a7e62b870246a15` | Live checks asserted the newer CSV side, file, column, expected/found values and incompatible manifest field |
| 661 | `e8d93fb904701ee45408770463b68209fe7c7b73` | Full isolated distributed suite passed, including historical V1 compatibility and rejection of V2 with missing evidence; resolves audit milestone 627 |
| 662 | `d63deea7cb8d9a19c0e58c00a00e9a68135ed4cd` | Fresh MPJ build, reference state tests and verified cross-rank graph passed |
| 663 | `7a6b2de1d46555324d4e5496cbb2de76bef67749` | Fresh MPJ build and live global state assembly matched the reference across uneven and idle rank partitions |
| 664 | `a461a776b8f3619f86b17892b0be1276f263e1d9` | Real MPI verified initial state and each step, including uneven partitions, idle ranks and convergence |
| 665 | `97d9e525e296224039337e5182871ea56ade299a` | Diagnostic assertion checked exact step, owner, computer and state fields; live intermediate verification passed |
| 666 | `a8f550b0241094158f500479630690be1f8cc355` | Process-level fixture passed final-only mode but opt-in verification rejected the transient step-4 rank-1 observation |
| 667 | `df88933e312fa4ae6ece90ba8e92ef4e9d482dfe` | Tested the shared production validation on both valid states, stale/future steps and invalid activation values; live collective passed |
| 668 | `6ceda5b99f046a6f54ee15864134165af5ce0a8d` | All 31 bounded launcher cases passed, including nine new uneven, idle-rank and boundary-defence cases across every exchange mode |
| 669 | `398d31961d60646470229eb77724db0b2db21d26` | Four live cases passed: initial-only, immediate isolation convergence, boundary protection convergence and all 1001 snapshots at maximum steps |
| 670 | `6cbcef6cc91e8f1d12f472ddc199520b73179897` | Fresh build and eight verified alternating trials; propagation means 143.693 ms final-only and 269.829 ms with step checks |
| 671 | `35a388d234e70762b2826eeaf5607789c604f7e3` | Full isolated distributed regression passed, including adapter snapshot count, fault fixture and 35 bounded launch cases; resolves audit milestone 518 |
| 672 | `ec68d4f46d599b31ad91d4e61a0b3b202b71954c` | Fresh isolated build and known format bytes verified metadata, defensive copying and SHA-256 coverage |
| 673 | `2d69752403ca219ca90c880bbda9315e9a82989b` | Real MPJ completed-step snapshots matched the full reference for idle ranks, convergence and uneven boundaries |
| 674 | `85b849bdeb698695be9bdd675549bb7f4fd4b15b` | Round trip passed; rejected truncated, corrupt, unsupported, wrong-workload and internally inconsistent state records |
| 675 | `6b8a5ac0c02d755aa672a20ccbe5cc7dd1df1f49` | Verified create and atomic replacement, rejected overwrite of an unrelated file and preserved the newer graph snapshot |
| 676 | `21dc1a8dcc7bf5377c189e66ec866604502d35e0` | Live three-rank jobs saved at steps 2, 4 and 5, and another stopped only after persisting step 4 |
| 677 | `a5123ace7c7f60fddd4a0fb51d0c6560178cc59e` | Real three-rank checkpoint restored at step 4 by a fresh five-rank MPJ process; every restored node matched the reference |
| 678 | `06d46b0deb75f2633fc24da2d67aeeecb437403b` | Separate three-rank save and five-rank restart matched the uninterrupted final graph; checked snapshots and payload accounting covered only the resumed interval |
| 679 | `eb761534a08e3be3b6b9f4fa92573e8c47a28529` | Typed save-and-stop and restore passed with verified snapshot counts; PowerShell launcher verified stop/restart with a space in the path |
| 680 | `7601c8b1f1a5340478e5b3a52390d45830d0cdee` | Restart across rank counts matched uninterrupted state and counted only new payloads; real MPJ rejected wrong workload and altered digest |
| 681 | `98ccaf2bdd804b44e0f1e6ca5823aeea26d313e8` | Full isolated suite passed, including restart with changed ranks and exchange, checksum/config refusal and zero repeated steps after saved convergence; resolves audit milestones 533 and 543 |
| 682 | `bd2717c820dd81b0f5deaedb046791c9c6dabc6b` | Fresh core build and three independent clients with real framed loopback workers persisted one result, resumed four, then reread all five without a worker |
| 683 | `d51b09ea49152d71ed76940338851c4bb88ba598` | Existing owner lock from 989fd2d refused a second live client, preserved the checkpoint and was released for a subsequent client |
| 684 | `bd03ec589eb9e571089d48f4b423307fbc00b7d6` | Rejected missing/trailing bytes, negative declared counts and invalid re-signed slots while preserving normal cross-JVM recovery |
| 685 | `005f594cbef0bfb0ab31763e1d3dd6ed2c2e7c89` | Partial and interrupted writes preserved prior bytes; a new JVM restored them with an abandoned temporary file present |
| 686 | `d6e76055fef296f554b9fcd6fcd416148b7cb150` | Injected unsupported atomic move after complete staging, preserved exact prior bytes, cleaned staging and restored them in a new JVM |
| 687 | `1b9bd84ddf18ce15323cd62d2c800fd084261527` | Two loopback workers deterministically saved task 2 before blocked task 1; a replacement replayed 1, 3, 4 and 5 with original identities |
| 688 | `99e5ae09da635d712b39bd0fb697cd9c7ba69d28` | A real client JVM halted during an unfinished staged write with its lock held; a new JVM restored one durable result and executed only four pending tasks |
| 689 | `460114e168528337de1c28b899a9142e4d783204` | Framed fixture computed then lost the second reply; checkpoint restored only the verified first task, and one replacement session completed the four pending tasks |
| 690 | `c00ff98e5cab4d8d502bfe0ec66cb8571d84518d` | Framed loss, resumed and restore-only cases verified terminal, persisted, attempt and possibly executed counts; legacy API tests passed |
| 691 | `5142697616cbdff1500c6d616cadbc8f3c468966` | Full isolated suite passed including cross-JVM interruption and ownership, partial staging, atomic failure, sparse restore and ambiguous framed retries |
| 692 | `55efc1efa44becfe18d600380b0e68f4ce83c80d` | Core and live legacy/framed checks passed; a 180 ms configured duration closed a local session before its 10-second idle limit |
| 693 | `499c91df0b91a4388771a65e0ec7afa5a75488c0` | Real loopback sessions applied the earlier limit in both configurations and emitted the corresponding diagnostic |
| 694 | `114ab022e05765483778bb946e40ed25b5611b7a` | Live regression verified both timeout orders and two successful framed sessions separated by a wait longer than the absolute limit |
| 695 | `4d99cc9c13e0ededc921770a8ce71a5ebe9ff752` | Live sessions verified accepted/completed, denied, expired, idle and invalid events with compatible summary counters |
| 696 | `ea9ba66c896e5d6ad283bfa78447f62f69c26c8b` | Real worker reported one active slot, requested backlog and session-budget shutdown; invalid backlog was rejected before listening |
| 697 | `3f9b3333440068ceb63dfbc34cc1bdf763c2be36` | Local worker fixtures verified wrong result type/length, premature EOF, failure classification and that no following task was sent |
| 698 | `2948d56cc71ef4e0f91dc41bf62bc1a78d359940` | Compiled historical 236374b in isolation; its real worker served legacy and refused framed opt-in. Current worker returned structured unsupported-version rejection |
| 699 | `c02c87f9e2604d7875c8350c9d46784ea907b937` | Live IPv4-mapped address and expanded IPv6 loopback allowlists accepted their matching framed clients; prior denied-peer check passed |
| 700 | `4edbc23711af04b0eed595c19e3f4b33e810c4d7` | Two real local clients showed one active processing slot, queued handoff, exact session-budget closure and unreachable health endpoint after exit |
| 701 | `dbad70aee020446bf63736c99d5900ae9bc6b7a4` | Full isolated suite passed with 85 PowerShell reliability checks, IPv4/IPv6 live workers, resource limits and protocol regression; resolves audit milestone 564 |
| 702 | `c8d09b9e7a4e0770bc943e6915284e61f3c1b028` | Bounded raw-byte line scanning and recent line/byte limits passed; both real MPJ adapters verified results with the default window |
| 703 | `ca1d7558284bdc755a92c3775b83caa743596653` | Both adapters verified real results; a zero-diagnostics buffer preserved required rows, latest checkpoint evidence and rank failure markers |
| 704 | `99a6c966d196107cc2e3f97483f592d4274a9884` | Verified exact UTF-8 input byte, line and truncation counts; both real adapters and checkpoint runs passed |
| 705 | `b296cdf912bb7f63c8670a31e3eddd841af32048` | High-output child retained only the latest bounded diagnostic and verified records with exact counters; both actual MPJ adapters passed with zero ordinary retention |
| 706 | `725c891309b20222e840dc178a2538f1a64fcee3` | High-output subprocess drained without blocking, stopped invoking a failed observer and returned its original exception as the cause |
| 707 | `7d62ac426f3b53a77072e591da88489595931180` | A stalled observer was interrupted while high-output child verified successfully; dropped notices were counted and ordinary live adapter callbacks still matched |
| 708 | `265688ac824cbf6f1158e21ffdcb69e2c6674d6b` | Timed-out child fixture verified both parent and child exited; bounded output and real MPJ batch remained operational |
| 709 | `2c7baa238a818bf903fb31de10faab21bfdb3718` | Local child fixtures covered timeout with incomplete stdout, exited parent retaining an inherited pipe and caller cancellation; real MPJ backend matrix passed |
| 710 | `114bc80a31a55d196dcb568a08ba6db814751336` | Verified typed timeout, exit code and bounded output, observer failure cause and real MPJ checkpoint refusal through compatible IOException paths |
| 711 | `8bcbb84564d73576974fb6fa954a94547703ef31` | Full isolated suite passed both adapters, zero-retention results, high-output and slow/failed observers, plus timeout and process-tree cleanup; resolves audit milestone 585 |
| 712 | `1980b2d9b6b4259126233089a8b19703e272730f` | Runtime trace recorded all six selected task IDs and retained independently visible reassignment and terminal events |
| 713 | `56a9082f73d737ff2892ba9d48c527b7176d52b3` | Live worker trace saw request-write starts and flushed requests for tasks 1 and 2 but no dispatch for selected unsent task 3 |
| 714 | `8937ffc73f3091e920cf906452605dbf3069f869` | Runtime fixtures distinguished unsent task 3 from the possibly executed task 2 and preserved existing charge/retry accounting |
| 715 | `571b0a207d86acce2bcf30f7fbd4636cd072e922` | Live retry regressions verified write and flush ordering, uncertain outcome/retry/redispatch, retained monotonic sequence and uncharged unsent work |
| 716 | `ae1303a55ab7145231109f83b62a352de5b7992c` | Real MPJ run emitted distinct start and completed-step records from all three ranks and verified the graph |
| 717 | `376e3b3662588356765662d20907c8a2ba1ca13f` | Three live ranks each published one progress record in 120 steps, with separate start and final records; no progress is emitted until both time and step gaps are met |
| 718 | `defe3d1f01e905db51de028f4bb1cc14152ba9be` | Live typed callbacks and retained records agreed for all ranks with zero ordinary diagnostic retention; result verification passed |
| 719 | `856085b721eca3f182a0b43c5bea4d00c9a3edff` | Real idle ranks completed their lifecycle, injected failures published FAILED on all ranks, malformed/duplicate/incomplete traces were rejected and live cancellation emitted no completion |
| 720 | `aacb77a693c6bada0897a430540308f361970106` | TCP and MPI CSV schema/identity, filtering and existing-file preservation verified against runtime traces |
| 721 | `34129dfddeea2dba101f0270590d81995030d1ff` | Full isolated suite and 16 measured verified local trials passed; documented TCP transmission boundaries and live rank semantics, resolving audit milestones 574, 575 and 579 |
| 722 | `d66316ceb1be00a42ebcf20c6d9922037394325c` | Live non-blocking ranks reconciled both timed regions to exchange wall time; metrics CSV and bounded result parser passed |
| 723 | `19c8daf62ae9e0dd656dd74c63f2d6b914e1aa92` | Eight verified matched four-rank trials; mean propagation 329.029 ms before wait and 294.749 ms after wait; no runtime-overlap claim |
| 724 | `0497f1dad8604f60ffbde011be4d48d0e2ebf092` | Versioned rank rows and CSV verified call counts for active/idle ranks, each exchange mode and resumed intervals |
| 725 | `925513e0d896e61fe8ae028ec93843c2df91b0ad` | Live graph CSV verified logical counts and an empty runtime transport field; documented measurement boundary |
| 726 | `d5b6cfcc4464d54fd4e96394cf07213f32121012` | Known fractions and zero-duration handling verified together with live graph CSV and idle ranks |
| 727 | `72079c1a500e38ea0a6da48b93eabc8d4fa130ac` | Nine measured and three warmup four-rank runs verified full final state and boundary calls; retained raw CSV |
| 728 | `4aa97710aa04c87f8bc4e7c1c92016632f30d613` | Live valid trial accepted; duplicate execution identities and mismatched strategy rejected |
| 729 | `6af7c8dfebf2bc3879aa25e0970c30c05230e71b` | Formula edge cases and live four-rank CLI output with explicit 0.25 serial fraction verified |
| 730 | `a0728816c0e0513d302793bbdef7ca95e7f012a6` | Fresh mixed archive and replay verified checkout fallback, compiled bundle and runtime jar fingerprints and archive integrity |
| 731 | `9ab45feffb3b83054669396b3bb90f9af17e88fb` | Six comparable measured launches and full S31 isolated suite passed; logging and documentation distinguish local exchange timing from MPI wire activity |
| 732 | `4e469bb6d71b347e65745fab02c988e94827e240` | All 11976 valid graph and rank combinations plus invalid bounds and empty rank indices passed from a fresh build |
| 733 | `b9d542765d90b8d759efd4c7df1ed2f3ff944bd4` | Forty-two bounded MPI launches passed, including zero-step, converged isolation and twelve-rank whole-chain checks for every exchange mode |
| 734 | `cc19152452c71ebb9f490efe33077f3159b5cddf` | Historical homogeneous rank versions, resumed jobs and bounded output passed; ambiguous markers, unsupported/mixed versions and invalid timing were rejected |
| 735 | `f7701968fba97af49235b79c110f8dd17b41f68a` | Live isolated graph deployment succeeded without batch entry points; batch refused that deployment and passed from the full build |
| 736 | `522770cde92db402e9fa97d76ce91beec68d8cbd` | Round-trip, noncanonical token rejection, actual interrupted graph archive and byte-preserving torn terminal record recovery passed |
| 737 | `3861d539c32104a946ed3b724e8877376e9b18fa` | Unchanged archived TCP and graph arguments worked in a temporary project with spaces; refused TCP case left trace and later verified MPI case finished |
| 738 | `907c12dd44af0da1f758a725626755064694a409` | Full fresh build, 24 Java suites, 85 TCP reliability checks, 42 bounded MPJ launches and all 11976 layouts passed |
| 739 | `669a09f8de6d5956948c561f991548cb73019f11` | Remote Hamza tip confirmed, 176 snapshot sources compiled separately, TCP and 1/3/5/12-rank MPI application checks passed |
| 740 | `fd17d61e2b311c053cd8e81f5c2cb75f1236d52a` | Original 170-row order and classifications and 16-commit coverage verified; 15 findings reconciled against third-plan evidence |
| 741 | Commit containing this row, with subject `docs(distributed): close the third plan at the verified handover (unit 741)` | Checked the handover links, all 90 milestone mappings, remote branch tips, local attribution, and working-tree state |

### Final third-plan checkpoint

Units 652–741 are complete, one verified local commit per unit. No third-plan unit was classified as previously satisfied. Four original audit milestones retain that classification (556, 559, 560 and 562). The [original audit reconciliation](sultan-advanced-milestone-audit.md#third-plan-reconciliation) closes twelve of the fifteen original findings and records the scope of the three remaining partial measurements (516, 594 and 595).

| Measure | Starting checkpoint | Final third-plan checkpoint |
| --- | ---: | ---: |
| Reachable on `sultan-distributed-mpi` | 194 | 284 |
| Author-email matches for Sultan | 169 | 259 |
| Combined unique reachable on Sultan and Hamza's recorded tips | 666 | 756 |
| Local commits ahead of `origin/sultan-distributed-mpi` | 0 | 90 |

The remote advertised Sultan at `194dec5e851b8e5894211c8955a3eaf958541c36`, Hamza at `b42ca26b09570716b9fb4014869ea8738e674efa`, and main at `f056db7c53c310ba58e3c39a43b3515c789290b3`. The 90 third-plan commits remain local. The isolated verification used the application source at unit 737 (`3861d53`). Units 738–741 record verification, compatibility, audit reconciliation, and handover.

The implementation is ready for project-owned manual integration. Local verification passed 24 Java suites, 85 PowerShell TCP reliability checks, and 42 bounded MPJ launches. Hamza's read-only compatibility suite passed separately. Physical MPI placement and LAN tests, final application integration, evidence collection, and academic deliverables remain with the project members. [Regression results](distributed-verification.md#third-plan-verification-on-december-9-2026-pkt) [Application compatibility](distributed-application-contract.md#december-9-compatibility-check) [Manual handover](sultan-manual-integration-handover.md#current-engineering-checkpoint)

## Fourth development plan

Baseline ef2588e3e3189c0def80273b4c8ae3cd54bd3bd6. The branch started with 284 reachable commits, 259 Sultan author-email matches, 756 unique commits across the recorded development tips and 90 unpushed commits.

| Unit | Supporting commit | Verification or disposition |
| --- | --- | --- |
| 742 | `d8e01b5c1544b626c01e0131927ed831707a8d23` | Identities, duplicate rejection, missing endpoints, self-loop, isolated vertices and immutability verified |
| 743 | `2c2662a4f4be013f0a81b65662d740e3ca5c1ebd` | Undirected incidence, self-loop, parallel edges, stable node indices and isolated rows verified |
| 744 | `deacea8a3895829b073a70c96e677141b0a83cae` | 17-node ring has stable identities, degree two and repeatable edge ordering; size bounds rejected |
| 745 | `541de5e0aa3f677c4e8f58b20fad9445b11448c2` | 23-node star has a 22-edge hub and 22 degree-one leaves; deterministic edge order and size bounds verified |
| 746 | `89d9ccf2eb3d720ba2267d6d6954b05f46372905` | 4 by 7 grid verified 28 vertices, 45 edges, corner/interior degrees and deterministic layout; one-dimensional grids and bounds covered |
| 747 | `d9a3ae8e07f7d1d929342f7f7d7b768d31730a6e` | Three-ary depth-four tree verified 121 vertices and 120 edges with root, internal and leaf degrees; depth zero and rejected limits tested |
| 748 | `de48801aed7e97c2becc77609d994881ea72e8ed` | Seeded 80-node graph repeats edge list exactly; zero and complete probabilities, canonical edge ordering and invalid bounds tested |
| 749 | `013171c626645b046cb1d8c90f6d060ead279ac4` | Four seeded clusters expose exactly five distinct inter-cluster edges and repeat identical edge lists; invalid parameters rejected |
| 750 | `902922847744a095b2d6c19b09899fc8867b522c` | Versioned base64url UTF-8 round trip preserved identifiers and edges; node, edge and byte limits and dangling endpoints rejected |
| 751 | `cc01ef76c024d3e81898ab2283aedcd2ecb2b493` | Connectivity verified for ring, star, rectangular grid and bounded tree; seeded random and clustered graphs verified reproducible, including allowed disconnected samples; prior identity and import/export checks retained |
| 751 | `33066d842fd3a4e55b6858c47ba276d359263974` | Connectivity verified for ring, star, rectangular grid and bounded tree; seeded random and clustered edge sequences verified reproducible; prior identity and import/export checks retained |
| 752 | `84d19a5dce03d7b2932c8bbc2c61b012f087e0f0` | Four-rank owner vector defensively copied; vertex and rank lookups and invalid ranges verified |
| 753 | `9c19715e73198a61c2547296ceb747fd1843ae59` | Five-rank uneven assignment keeps vertex order, distributes 12 vertices 3/2/3/2/2 and regenerates deterministically |
| 754 | `ec0cb8d97f47984521e1e0728623f174e82c73f9` | Uneven 12-vertex graph maps cyclically to five ranks with deterministic owner vector |
| 755 | `b64fe878819533b38a18d015d30b0e5b6df9ac55` | Ring traversal order assigned in balanced deterministic chunks; all ranks received four vertices and isolated components were retained |
| 756 | `8305b3177bc8bd8965099d299b32f00005bab57e` | Star hub ordered first and assigned to rank zero; four-way assignment reproducible and uses vertex-degree load |
| 757 | `0efcca1f02dab30518e98a4d5368cd06b2a2c45c` | Greedy grid assignment is deterministic and did not increase cross-rank edge count over contiguous baseline |
| 758 | `e94cc067a4ff938ba6b58c39ecd0aef38dcbe6d4` | Ring partition verified three cross-rank edges, correct boundary vertices and sorted neighboring rank IDs |
| 759 | `b8794ce625ca4b1ff257210f82b702333eed40fa` | Three-rank ring fixture matched min/max vertex counts, degree sums and cross-partition edge count |
| 760 | `4f377117a25cf6b60f0501029d586d18a76be96a` | All five strategies reused the same immutable 64-node grid and four-rank configuration; deterministic comparison CSV contained every strategy |
| 761 | `d325cc0f52455ea9e12096503bae9231f79ab76f` | All five strategies passed vertex ownership and edge count invariants across six topology families and one to nine ranks |
| 762 | `aaa99480c61d472b71fb4803f7f3e56edaefe3c8` | Multi-edge per-step propagation, isolation, protection, empty-state convergence, duplicate and range validation verified |
| 763 | `ac890acf4e57fe9a6504fde9105df9e853bb82e3` | Three-rank contiguous ring state initialized only owned vertices, advanced with prior global snapshot, and rejected invalid rank/state inputs |
| 764 | `680256f100820ae394a59534ee445bd9684ba005` | Versioned integer payload round-tripped grid topology size, owner vector and defenses; invalid header, truncation and duplicate nodes rejected |
| 765 | `5b6e5311d3f7abf421ff45f3c2ba298b93ebf448` | 20-node grid plan identified only adjacent remote ranks and included only locally owned send vertices |
| 766 | `d3d6a6ef13e50301aded9a3383754e6d815060ad` | Five-rank round-robin ring propagation matched independent sequential state at each of seven steps |
| 767 | `504e15665769c79778a8df31086610c06a05e490` | Five uneven rank snapshots reconstructed node-for-node and matched compromised reduction; missing-rank vector rejected |
| 768 | `afb353dfb2a6d72c4b598bb9ee118327070ba208` | Five-rank defended ring step matched sequential reference with isolated and protected vertices at cross-rank boundaries |
| 769 | `964489a97e809f1f3cbdaf4bb00b09b413523bc3` | Final unchanged state counted as a fifth synchronized step after full nine-node ring propagation |
| 770 | `07c19b58fd8f6cd2b956b3214d8c76d55a959528` | Five graph snapshots with isolation and protection matched reference; injected transient mismatch identified step three |
| 771 | `ede57138df8404d428df42e367d4679d1e68f739` | All arbitrary topology, strategy, reference, rank-local state, config and collective-kernel suites run in the standard isolated verifier |
| 772 | `efa722049d2752ce6463139712f27129f9b262a0` | Peer schedules include only cross-partition edges; logical edge and endpoint-reference totals match the partition boundary |
| 736 | `6d88b16773ea24ed3ea282bb5a7a4292c2545fb0` | Fresh isolated archive checks confirmed durable interrupted and pending states after thread cancellation; assertions now verify persisted outcome rather than exception wrapper type |
| 773 | `183c1b05f4df16023745d6e07fdb06f009e1392e` | Verified one sorted entry per vertex per destination, reciprocal order and exact payload sizes on grid and star |
| 774 | `7d0de8b57c9356b0e4de9becf906988be6abad67` | Five live ranks passed variable-length exchanges and step validation on ring, star and idle-rank fixtures |
| 775 | `f1c625c13f848e184193db4d401962fcc8a17202` | Live five-rank checks validated blocking and nonblocking payload parity, asymmetric peer sizes and idle ranks |
| 776 | `8f8ca17d97582456464a78c7dad7242e958d0d0b` | Repeated live blocking and nonblocking sparse exchange verified buffer reuse with changing values and empty peers |
| 777 | `deee390264fe896e8fffd91e77a35f45e1923d7e` | Five live ranks verified compact blocking and nonblocking messages including a star payload spanning multiple words |
| 778 | `4f8817d33fcbce656344dc5263c0f1fbaec6257f` | Live ranks verified full initial synchronization followed by empty and populated deltas with persistent remote state |
| 779 | `465a052670a5acf96a8a93e3b852d7331ed36e9c` | Fresh launcher accepted a five-rank 171-node delta simulation with per-step verification and rejected an invalid strategy |
| 780 | `87fc02d1d4ca9ae6656359ced19331f601b0c53e` | Bounded local launches verified identical step and final states for every exchange mode, idle-rank delta and invalid selection; legacy MPI cases also passed |
| 781 | `4b106371a633e30b77d4561e72cccd380eadef9d` | Fifteen measured four-rank trials and five warmups verified identical final state; full isolated distributed regression passed |
| 782 | `ffb810911913048c7692279419eb9c167cf4433d` | Checked repeatability across reconstructed tasks and independent execution, slot, size, step and scenario fields |
| 783 | `0f7cc814d2865e220250476164b02f732f93f3b4` | Legacy bytes and framed validation passed; durable capability requires enablement and its identity frame round-trips |
| 784 | `1d7c43d037323c64716d04c588b079ade6604e63` | Fresh checks verified durable encoding and storage, duplicate publication refusal, case totals, checksum and truncation |
| 785 | `e626aa16fff6336733d069fc3738d4608c69f9b2` | Checked known and absent slots, corruption rejection and stored identity without relying on a filename alone |
| 786 | `2f5e5537c8ee8b9061390d49f085918c48307bef` | Two identical requests returned the same verified total with one computation; a new store instance reused the saved result |
| 787 | `a55c5d46534e6e4edcaafeb285d8186eb8a43f58` | Conflicting same-slot workload raises a typed refusal without computation or mutation of the completed record |
| 788 | `0726e75dd44035b9c85ad706af63a11f160bd835` | Verified restart recovery, intact existing results, and refusal to treat an interrupted staging file as completed |
| 789 | `bbcaa6fbf376229ebc07fb9d683b774510a48b77` | Two-record capacity refused new work publication, preserved existing retry records and removed abandoned staging files |
| 790 | `c58edec4c3139061769c85089c44148b06c0aad9` | Loopback subprocesses preserved a lost-response result, reused it after restart, refused a conflicting slot and served legacy traffic |
| 791 | `a9710345d5308c61f3c3edd378d5a0d84aacef63` | Two loopback scheduler invocations after worker restart avoided both recomputations; legacy and full isolated distributed regression passed |
| 792 | `a5b7e63c1f96fa6fe96a713379c9ff5a447ce4a7` | Verified installed library hashes and inspected timing, request, message-status and multicore-device API signatures and overhead accessors |
| 793 | `6984663fd496ef48639b3331dc3b51c1bc555117` | Five live ranks exposed unusable Wtick on this MPJ build; report identifies Java timing and marks internal traffic unavailable |
| 794 | `e0fdcfdb6ba7f353dbbd994ee1bf9c137edcf847` | Live profiled delta graph kept verified outcomes and emitted logical words with transport and internal message fields unavailable |
| 795 | `3d510c29cb1c6ed1a0070d82be5b9be30320c8ed` | Live five-rank star produced 64 Irecv, 64 Isend and 40 Waitall calls for eight delta steps |
| 796 | `7df16f3f760bad582620c46bdaf926bcf76c38a6` | Live delta run preserved exact invocation counts and emitted separate nanosecond sums for posting and completion |
| 797 | a5b7e63, 6984663 | UNSUPPORTED in installed multicore runtime: no collective-internal message counters found in inspected APIs |
| 798 | a5b7e63, 6984663 | UNSUPPORTED in installed multicore runtime: public message status reports application elements; actual transport byte counts unavailable |
| 799 | `d7ea55ca09db67d437a7611f2d3323fe5984a607` | Twelve verified two-rank samples found first query completion in 0 of 6 immediate and 5 of 6 compute-first trials |
| 800 | `7723be1afb409696ee998b7a239cd52822b84d7c` | Eight retained alternating runs verified identical final state and logical payload, exact enabled counts and blank disabled counts |
| 801 | `300457d8be7b7be7b88bf118d03d24e8775fee28` | Full isolated regression passed with the live capability report and application profiling checks; all three runtime limitations remain partial |
| 802 | `5fa55f914b0052fd3762bf7fda07b379b0068554` | Five local ranks verified the copy control with one warmup and three retained samples |
| 803 | `2adccd7abfabd2a8f0563f81b9502e3e65b85ef9` | Two local ranks sent and echoed 17 known words across warmup and measured round trips |
| 804 | `d18c764f749023a27b0be257c10a1514b8787bb1` | Live two-rank 16,384-word transfer verified every received word and recorded the maximum endpoint interval |
| 805 | `b05d908d56f02c2c418c4bb905a03c49716c45ec` | Five local ranks verified exact broadcast payloads in all measured and warmup iterations |
| 806 | `ae22d9ad009e22bcefb9aea08d19893b5e3b6add` | Five live ranks verified distributed rank-specific scatter blocks and ordered gathered data |
| 807 | `a4790f58122d85751f2d270d8b4b0eeab72c1858` | Five live ranks checked the full vector sum for both root-only reduction and all-reduction |
| 808 | `f71fa024682c71746e23f355a4e9ebfd23c8097a` | Five live ranks timed barrier calls with an untimed rank-token reduction to verify participation |
| 809 | `7aa188e108e262b6bafe8eaaefbb8f57e59a8c8d` | Two local ranks verified identical 17-word payloads in blocking and nonblocking observations |
| 810 | `c0670f04d13b48e8e749fb91b5efceeb90526d93` | Known median, p95, byte-rate and zero-duration formulas passed before a live MPI measurement |
| 811 | `cd80b0a0431926a2423c484c116550b83a79f4c2` | Ninety-six payload-verified samples across twelve cases with two warmups each; full isolated regression and formula checks passed |
| 812 | `b90d38f7f6a5156d5bf43b08178791980736ab7b` | Five live ranks verified one step from two nonadjacent seeds against the sequential reference |
| 813 | `c56e9ee1985ba2bbd1b6b9ff989bf5519c823ee3` | Five local ranks verified that two protected vertices rejected new state across partition edges |
| 814 | `4d1e4236ecf212d8985b517460382b9da0a08fac` | Five local ranks verified that isolation blocks incoming and outgoing state while retaining existing compromises |
| 815 | `6700754d6fbe0e306515ba15b4ee6041c4f7a1c2` | Five live ranks matched the sequential reference as two infected frontier vertices were isolated before the second step |
| 816 | `156a041011d973cdb427dd4c46f434dbf4cac376` | A five-rank delta run verified that two scheduled protections blocked the second ring wave without clearing prior state |
| 817 | `69c62ab7c0d9fc5f50084ca0fc05427eee3d2851` | Five live ranks verified the seeded ring scenario at each step and reported the scenario seed |
| 818 | `af308c5acd7b148313b6420e8af7abe4e7882d4c` | Five ranks emitted the expected post-step compromise and scheduled defense counts alongside differential verification |
| 819 | `eed533a203870b65a36dc3f1d1de54fa1179d7a3` | Live scheduled protection prevented six of eight new compromises on a nine-vertex ring against the verified baseline |
| 820 | `276316bfb5d9fae057c7745862d6406217095244` | Live cases verified scheduled defenses with three strategies, repeatable seeded state with two strategies and final-only reference agreement |
| 821 | `03178d655665f74dac4a3f9b718c2edba2a3220e` | Six verified runs reproduced matched undefended, scheduled isolation and protected wall totals; full isolated regression passed |
