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

Each worker handles one request at a time. The coordinator assigns the next
pending task when a worker finishes. Start workers with enough sessions for the
batch. The busiest worker can process every task if the others become unavailable.
Each connection carries one task and uses wire ID 1. The returned task ID in the
Java report is the task's one-based position in the input list.

- The request takes immutable snapshots of the task and endpoint lists. The API
  takes 1 to 64 distinct resolved endpoints. Tasks take 3 to 1000
  computers, 0 to 1000 steps, and one of the three `NetworkFactory` defence IDs.
- Each result reports its endpoint, attempt count, status, and either the
  verified total or a diagnostic. Reports preserve input order. The progress
  callback receives each terminal result once on the calling thread as it
  becomes available.
- Worker statistics report attempts, accepted results, cumulative request
  duration, and the most recent observed status. A worker with zero attempts
  has no observed status. No extra connection is opened to check health,
  because every accepted connection counts toward the worker's session limit.
- A transport failure removes that endpoint from the current batch and allows
  reassignment to another worker up to the configured limit. An invalid response
  removes the endpoint and ends that task. A lost response can lead to duplicate
  simulation work. The coordinator accepts at most one result per input task.
- Run the API on a background thread for a GUI. Interrupt the calling thread to
  close requests in flight. A worker can finish computing a scenario whose
  connection has already closed.

The request duration includes connection, worker processing, and the response.
Batch elapsed time includes dispatch and progress callbacks. Both are measured
in the coordinator JVM.

## Regression checks

```powershell
javac -d out src/cybershield/*.java
javac -cp out -d out tests/cybershield/*.java
java -cp out cybershield.DistributedBatchChecks
```

The loopback fixtures cover concurrent dispatch, dynamic assignment, ordered
result aggregation, transport failure, reassignment, invalid responses, exhausted
workers, cancellation, and socket cleanup.
