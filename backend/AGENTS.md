# CyberShield distributed development

These instructions apply to Sultan's work in `D:\CyberShield` on `sultan-distributed-mpi`.

- Sultan owns TCP workers and coordinators, MPI and MPJ Express, distributed workloads and scheduling, recovery, distributed benchmarks, backend contracts, and their automation and documentation.
- Hamza owns the Swing application, CPU parallelism, CUDA, and final application integration. Read Hamza's active branch only when checking compatibility. Keep simulation traffic on loopback or explicitly authorized project endpoints.
- Follow the [roadmap](docs/sultan-development-roadmap.md) from the [verified checkpoint](docs/sultan-development-progress.md). Reuse working implementations and record supporting commits for previously satisfied milestones.
- Compile into fresh output when practical. Run targeted checks before each commit and all applicable checks at phase boundaries. Preserve existing artifacts and benchmark measurements.
- Verify the branch and authorized Git identity. Stage explicit paths, review the staged diff, run `git diff --cached --check`, and make one meaningful commit per independently reviewable milestone. Record verification and push status. Push only to `origin/sultan-distributed-mpi` with authorization. Preserve shared history and the other branches.
- Complete engineering by December 9, 2026 at 11:59 PM PKT. The project members own physical integration, final branch integration, evidence, and submission on December 10.
- The advanced extension starts with milestone 385, followed by S16 through S23. Stop after locally verifying the extended handover or when the engineering deadline requires a stable checkpoint. Continue to use synthetic simulation workloads and authorized endpoints.
