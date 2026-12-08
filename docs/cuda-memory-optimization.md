# CUDA memory optimization

## Baseline allocation and lifetime

In the original [native simulator](../cuda/CudaContainment.cu), each scenario allocates four device arrays of `N × sizeof(int)` bytes. Two arrays hold the current and next states. The other two hold isolation and protection flags. Ordered launches in the default stream alternate the state buffers by swapping host pointers. Each thread writes the next state for its own computer, so the scratch array requires no initial upload.

The scenario releases all four arrays after the final state download. The four standard scenarios therefore perform 16 allocations and 16 frees in one executable run. Peak live payload is 16 bytes per computer, or 160,000 bytes for 10,000 computers with the Windows CUDA build. CUDA driver metadata and allocation granularity are separate from these payload sizes.

## Host-to-device inputs

The original scenario uploads three synchronous integer arrays before its first kernel. They hold the initial compromise, isolation flags and protection flags, respectively. The combined payload per scenario is 12 bytes per computer, or 120,000 bytes at the maximum chain size. Across all scenarios the original executable uploads 48 bytes per computer. The next-state buffer is written by the kernel.

The initial state always represents a compromise at Computer 1. The simulator accepts a single isolated computer ID and a single protected computer ID per scenario. A zero ID disables that defence. These invariants make the three uploads candidates for compact device initialization, subject to state-by-state verification and measured timing.

## Measuring memory overhead

Build the native simulator with `CYBERSHIELD_PROFILE_MEMORY` defined to report host-observed allocation, input transfer, final-state transfer and release intervals for each verified scenario. It also prints the existing CUDA propagation event interval and wall-clock GPU total. The diagnostic clock observations introduce some overhead, so both baseline and candidate use the same profiling build configuration when comparing these categories.

A zero-step run isolates setup, memory operations and cleanup from propagation. GPU total minus propagation in the normal output is a residual that includes several host and CUDA runtime operations. The diagnostic build measures those memory operations separately.

## Device-to-host result

Each scenario downloads the final current-state array once, at 4 bytes per computer in the original build. The propagation end event establishes completion when the step count is positive. At zero steps, the original current buffer still holds the initial uploaded state. The CPU then compares every returned state against the sequential reference and an independently calculated expected mask.

Downloading only the compromised count would lose the position checks. Because native GPU states are binary, a narrower representation could reduce payload while retaining the same per-position comparison. The host also checks the expected state independently of the GPU representation.

The host also creates initial state, defence flags, GPU result, CPU result and independent expected-state vectors. Two CUDA events measure the propagation interval. The existing GPU total-time clock starts after event creation and stops before event destruction.
