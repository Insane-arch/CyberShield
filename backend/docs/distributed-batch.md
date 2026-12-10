# Dynamic TCP simulation batches

`cybershield.DistributedBatch` runs independent chain simulations on a configured
list of workers. It uses the existing `WorkerServer` binary protocol. The
fixed `MultiWorkerCoordinator` command continues to provide the three-scenario
comparison and its existing result table.

```java
var tasks = List.of(new DistributedBatch.Task(100, 99, NetworkFactory.NO_DEFENCE));
var workers = List.of(new InetSocketAddress("127.0.0.1", 5001));
var options = new DistributedBatch.Options(5000, 10000, 1);
var request = new DistributedBatch.Request(tasks, workers, options);
var report = DistributedBatch.run(request, System.out::println);
```

Use `task.sequentialTotal()` to run the same workload against a fresh chain in
the local sequential simulator. This provides a reference for correctness and
benchmarking.

Each worker handles one request at a time. Start workers with enough sessions
for the batch. A surviving worker may need to process the remaining tasks
after another endpoint fails.
By default each connection carries one task and uses wire ID 1. The returned task ID in the
Java report is the task's one-based position in the input list.

Set the fourth `DistributedBatch.Options` argument to choose a maximum of 1 to
100 tasks per connection. The three-argument constructor keeps the default of
one. Larger sessions use consecutive wire IDs while preserving the input task IDs.
The scheduler publishes replies on the calling thread after each connection ends.
A failed session retains its verified replies and requeues tasks whose requests
were never started. An attempted task with a lost reply is replayable within the
retry limit and appears as `possiblyExecuted()` in the attempt history.
The worker may have computed that task before its reply was lost.

`Report.connections()` provides per-connection counts and durations.
`establishedConnections()` counts completed connection attempts that reached
the worker TCP listener. Use connection counts for worker session sizing.

- The request takes immutable snapshots of the task and endpoint lists. The API
  takes 1 to 64 distinct resolved endpoints. Tasks take 3 to 1000
  computers, 0 to 1000 steps, and one of the three `NetworkFactory` defence IDs.
- Each result reports its endpoint, attempt count, status, and either the
  verified total or a diagnostic. Reports preserve input order. The progress
  callback receives each terminal result once on the calling thread as it
  becomes available.
- Worker statistics report attempts, accepted results, cumulative request
  duration, the most recent observed status and the last successful request
  time. A worker with zero attempts has no observed status. For active status
  outside a batch, use a configured [worker health port](persistent-worker-server.md#worker-health-monitoring).
- A transport failure removes that endpoint from the current batch and allows
  reassignment to another worker up to the configured limit. An invalid response
  removes the endpoint and ends that task. A lost response can lead to duplicate
  simulation work. The coordinator accepts at most one result per input task.
- Terminal failures carry a `failureKind()` and diagnostic. The report's
  `attempts()` list retains each completed try, including failures that preceded
  a successful reassignment. `retryAttempts()` counts second and later tries.
  `recoveredTasks()` counts tasks that returned a verified result after a retry.
- Run the API on a background thread for a GUI. Interrupt the calling thread to
  close requests in flight. A worker can finish computing a scenario whose
  connection has already closed.

The request duration includes connection, worker processing, and the response.
Batch elapsed time includes dispatch and progress callbacks. Both are measured
in the coordinator JVM.

## Scheduling policies

| Policy | Initial assignment |
| --- | --- |
| `DYNAMIC` (default) | Any idle worker can take the next pending task |
| `CONTIGUOUS` | Balanced contiguous blocks in endpoint order |
| `ROUND_ROBIN` | Consecutive tasks cycle through the endpoints |
| `runWeighted` | Contiguous blocks sized by positive `WorkerCapacity` weights, with remaining tasks assigned by fractional share |

Select a policy with `DistributedBatch.run(request, policy, onResult)`. For
weighted execution, pass the workload, endpoint weights, options and callback
to `runWeighted`. Each weight controls the initial task share. The coordinator
still limits each endpoint to one request in flight.

If an endpoint fails, another worker can receive its unstarted assignments.
The attempt limit applies to reassignments of tasks already sent to a worker.
The report's `completedTaskSpread()` subtracts the lowest completed-task
count from the highest across configured endpoints. This measures differences
in task counts. Check per-worker request durations to compare time spent.

## Dependencies and local verification

`DistributedBatch` is a core Java API. It schedules tasks through
`WorkerExchange` and `WorkerServer`. Both the worker and the local reference use
the chain built by `NetworkFactory` and the simulation run by `ScenarioTask`.
The TCP coordinator and workers require the compiled core classes and a
compatible JDK. MPJ Express is a separate dependency for the MPI entry points.

To reproduce the 100-computer, 99-step loopback comparison, compile the core and
start a worker with three sessions in one terminal.

```powershell
javac -d out src/cybershield/*.java
java -cp out cybershield.WorkerServer 127.0.0.1 5001 2000 3
```

In another terminal, start `jshell --class-path out` and run:

```java
import cybershield.*;
import java.net.*;
import java.util.*;
var tasks = List.of(new DistributedBatch.Task(100, 99, NetworkFactory.NO_DEFENCE),
    new DistributedBatch.Task(100, 99, NetworkFactory.ISOLATION),
    new DistributedBatch.Task(100, 99, NetworkFactory.PROTECTION));
var request = new DistributedBatch.Request(tasks, List.of(new InetSocketAddress("127.0.0.1", 5001)),
    new DistributedBatch.Options(1000, 2000, 0));
var report = DistributedBatch.run(request, result -> {});
report.results().stream().map(DistributedBatch.Result::compromisedCount).toList();
tasks.stream().map(DistributedBatch.Task::sequentialTotal).toList();
```

Both lists should be `[100, 1, 50]`. The local integration run produced these
totals and the worker reported three successful sessions before exiting with
code 0.

## Regression checks

```powershell
javac -d out src/cybershield/*.java
javac -cp out -d out tests/cybershield/*.java
java -cp out cybershield.DistributedBatchChecks
```

The loopback fixtures cover concurrent dispatch, dynamic assignment, ordered
result aggregation, transport failure, reassignment, invalid responses, exhausted
workers, cancellation, and socket cleanup.
