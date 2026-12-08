# CyberShield history and reporting

Open **History and reports** after completing a run. **Simulations** includes CPU parallelism, CUDA, TCP worker and local MPI simulations. **Benchmarks and comparisons** includes CPU benchmarks, measured CUDA trials, completed CUDA block-size sweeps and unified comparisons. Opening an archived CUDA result in another workspace leaves the current history as it was.

Use **Workspace** to restrict the list and **Search runs** to find an execution, ID, timestamp, or saved setting. Click a column heading to sort. Select a run to inspect its settings and result rows. The list displays timestamps in the computer’s local time zone. The saved timestamp, settings view and exports use UTC.

## Exports

- **Export CSV…** selects the CSV schema for the selected simulation, benchmark, or comparison. Simulation rows retain count and step data when the run supplied them. Benchmark and comparison rows retain timing scope, elapsed nanoseconds and applicable metrics. Empty cells identify unavailable values.
- **Save report…** supports Markdown and plain text. Supply a title and choose whether to include saved settings and result rows. The report always retains its run identity, workspace and timestamp. Report tables display duration in milliseconds and efficiency as a percentage.
- Choose the intended file extension and confirm before replacing an existing file. Data is written to a staging file in the destination folder before the completed file is moved into place.

## Local storage

On Windows the application stores completed runs under `%LOCALAPPDATA%\CyberShield\history`. Where that variable is unavailable, it uses `~/.cybershield/history`. Each run has a versioned archive named for its ID. Copying the folder to a backup preserves the metadata and results. **Reload history** refreshes the list. If an archive cannot be read, the status reports the problem while the remaining runs stay available.

**Delete selected run** removes the confirmed history entry. Earlier exports stay at their selected destinations. CPU simulation records retain step counts, while CUDA and collaborator simulations retain scenario totals. Unified comparisons preserve each timing scope and its verification level or per-mode error.

Run `cybershield.HistoryReportingChecks` from a fresh Java compilation to verify persistence, CSV fields, replacement failure handling and reports. See the [unified comparison guide](unified-comparison.md) for timing scope definitions.
