# MPJ Benchmark CSV Export

## Project Members

- Muhammad Hamza Naseer — 247121
- Sultan Majeed — 247187

## Implementation By

Sultan Majeed — CSV exporter and benchmark integration.

## Purpose

Save the six measured sequential/MPJ pairs in a machine-readable file
for inspection, calculations, and charts.

## Files

- BatchBenchmarkCsvExporter.java validates and writes measurements.
- BatchSpeedupBenchmark.java collects measurements and calls the exporter.

## Export Behaviour

Only rank 0 exports the results, after all warm-up and measured
result checks have passed.

Files are saved under:

out/benchmarks/

Each filename includes the rank count and a randomly generated UUID.

The exporter uses CREATE_NEW and refuses to overwrite an existing file.

CSV writing occurs outside the measured execution intervals.
Warm-up timings are not exported.

## CSV Columns

| Column | Meaning |
| --- | --- |
| run | Measured pair number |
| first_mode | MPJ or Sequential executed first |
| execution_mode | local_multicore |
| ranks | Number of MPJ ranks |
| tasks | Simulation tasks per batch |
| computers_per_task | Network size for each task |
| steps_per_task | Simulation steps for each task |
| warmup_pairs | Number of warm-up pairs |
| measured_pairs | Number of measured pairs |
| sequential_ms | Sequential batch duration |
| mpj_ms | MPJ batch duration |
| run_speedup | Sequential time divided by MPJ time for this pair |
| run_efficiency_percent | Per-pair speedup divided by ranks, multiplied by 100 |

Timings and ratios are written with six decimal places using a
locale-independent decimal point.

## Validation

Before creating the file, the exporter checks:

- The destination is not null.
- Configuration values are valid.
- Measurement arrays have equal, nonzero lengths.
- Timings are finite and greater than zero.
- Calculated ratios are finite.

The exporter copies the measurement arrays before writing them.

## Observed Export Check

The following three-rank CSV was created and successfully read using
PowerShell Import-Csv:

mpj-batch-ranks-3-a327f741-575c-4ad3-93c3-9de17679a986.csv

Six measurement rows were observed:

| Run | First mode | Sequential (ms) | MPJ (ms) | Per-run speedup |
| --- | --- | ---: | ---: | ---: |
| 1 | MPJ | 337.470200 | 140.450800 | 2.402765 |
| 2 | Sequential | 336.227300 | 132.053400 | 2.546146 |
| 3 | MPJ | 339.022400 | 137.185100 | 2.471277 |
| 4 | Sequential | 334.132300 | 132.833000 | 2.515431 |
| 5 | MPJ | 336.499900 | 139.923300 | 2.404888 |
| 6 | Sequential | 331.154100 | 132.257500 | 2.503859 |

This is a separate run from the earlier three-rank benchmark.
It does not replace the previously documented measurements.

## Inspecting a CSV

From the repository root in PowerShell:

```powershell
$latestCsv = Get-ChildItem .\out\benchmarks -Filter "mpj-batch-ranks-3-*.csv" |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1

if ($null -eq $latestCsv) {
    throw "No three-rank benchmark CSV was found."
}

$rows = @(Import-Csv -LiteralPath $latestCsv.FullName)

$rows | Format-Table run, first_mode, sequential_ms, mpj_ms, run_speedup

"Measurement rows: $($rows.Count)"
```

## Calculating Overall Speedup

Overall speedup uses:

average sequential time / average MPJ time

Do not substitute the average of the per-run speedup column.
These calculations can produce different results.

## Failure Behaviour

Export failures print CSV EXPORT FAILED.

A CSV export failure does not erase the benchmark's console results.
The current program does not guarantee a nonzero process exit code
for an export failure, so check the export message and file contents.

An I/O failure during writing may leave an incomplete file.
The exporter does not currently use atomic file replacement.

## Evidence and Limitations

Verified through the supplied PowerShell output:

- The named CSV exists.
- Import-Csv reads it successfully.
- It contains six measurement rows.
- Execution order alternates.
- Timing and per-run speedup fields contain numeric values.

Not independently exercised in this check:

- Rejection of an existing destination file.
- Invalid measurement-array rejection.
- Permission or disk-write failures.

Generated files remain under out/benchmarks.
Selected evidence files can be copied into docs/results and committed
without adding the entire generated output directory.
## Preserved Results File

[Download the verified three-rank CSV](results/mpj-batch-three-ranks-export.csv)

This file preserves the six measurement pairs listed above.
Its SHA-256 hash was compared with the generated source file to
confirm that the copy is identical.

## CSV Inspection Screenshot

![Inspection of the preserved MPJ benchmark CSV](screenshots/mpj-benchmark-csv-inspection.png)

Figure 1: PowerShell imports the preserved three-rank benchmark CSV
and displays six measurement rows. Each row includes execution order,
sequential time, MPJ time, and per-run speedup.
