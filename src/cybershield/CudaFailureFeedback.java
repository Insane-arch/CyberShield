package cybershield;

final class CudaFailureFeedback {
    private CudaFailureFeedback() {}

    static String summary(Throwable failure) {
        if (failure instanceof NativeProcessExecutor.NativeProcessTimeoutException timeout) {
            return "CUDA execution timed out after " + timeout.getTimeout().toSeconds() + " seconds.";
        }
        if (failure instanceof NativeProcessExecutor.NativeProcessException process) {
            return "The CUDA process exited with code " + process.getExitCode() + ". See Run output for details.";
        }
        return detail(failure).lines().filter(line -> !line.isBlank()).findFirst()
                .orElse("The CUDA operation failed. See Run output for details.");
    }

    static String detail(Throwable failure) {
        String message = failure.getMessage();
        return message == null || message.isBlank() ? failure.getClass().getSimpleName() : message;
    }
}
