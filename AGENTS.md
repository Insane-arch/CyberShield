# CyberShield development

- The engineering deadline is December 9, 2026 at 11:59 PM Pakistan Standard Time. December 10 is reserved for the user's physical integration and submission.
- Work in `D:\pdc-lab-project - Copy (2)` on `hamza-parallel-cuda`. Treat `main` and `sultan-distributed-mpi` as read-only. Keep discarded history untouched.
- Follow [the development roadmap](docs/development-roadmap.md) in milestone order and resume from [the progress tracker](docs/development-progress.md). Keep milestone numbers distinct from actual commit counts.
- Preserve existing outputs and benchmark evidence. Compile Java into a fresh temporary class directory. Run targeted verification before committing and phase regressions after integration. Record observed test and hardware results.
- Keep all propagation inside the synthetic network model. Distributed workers execute simulator workloads on configured project peers.
- Create meaningful local commits, stage specific files, and verify the branch, workspace, diff, commit hash, and commit count. Push only with authorization.
- Prepare the software and handover instructions for physical verification by the user. Milestones 422, 515, and 516 belong to the user.
