# CUDA memory optimization

## Baseline allocation and lifetime

In the original [native simulator](../cuda/CudaContainment.cu), each scenario allocates four device arrays of `N × sizeof(int)` bytes. Two arrays hold the current and next states. The other two hold isolation and protection flags. Ordered launches in the default stream alternate the state buffers by swapping host pointers. Each thread writes the next state for its own computer, so the scratch array requires no initial upload.

The scenario releases all four arrays after the final state download. The four standard scenarios therefore perform 16 allocations and 16 frees in one executable run. Peak live payload is 16 bytes per computer, or 160,000 bytes for 10,000 computers with the Windows CUDA build. CUDA driver metadata and allocation granularity are separate from these payload sizes.

The host also creates initial state, defence flags, GPU result, CPU result and independent expected-state vectors. Two CUDA events measure the propagation interval. The existing GPU total-time clock starts after event creation and stops before event destruction.
