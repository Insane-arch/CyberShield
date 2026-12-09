package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

public final class MpjProcessTreeChecks {
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    public static void main(String[] args) throws Exception {
        verifyTimeout();
        verifyParentExit();
        verifyCancellation();
        System.out.println("PASS: MPJ process deadline, inherited pipe cleanup and cancellation stopped owned processes.");
    }

    private static void verifyTimeout() throws Exception {
        var recorded = new ConcurrentHashMap<String, ProcessHandle>();
        try {
            MpjProcess.execute(fixtureProcess("stay"), Duration.ofMillis(1800), "owned-process-tree",
                    MpjOutputLimits.DEFAULT, line -> recordPid(recorded, line));
            throw new AssertionError("Stalled parent did not time out");
        } catch (MpjExecutionException expected) {
            check(expected.reason() == MpjExecutionException.Reason.PROCESS_TIMEOUT
                    && expected.program().equals("owned-process-tree") && expected.exitCode().isEmpty(),
                    "Wrong timeout diagnostic: " + expected);
        }
        verifyExited(recorded);
    }

    private static void verifyParentExit() throws Exception {
        var recorded = new ConcurrentHashMap<String, ProcessHandle>();
        var result = MpjProcess.execute(fixtureProcess("exit"), Duration.ofSeconds(3), "owned-early-exit",
                MpjOutputLimits.DEFAULT, line -> recordPid(recorded, line));
        check(result.output().stream().anyMatch(line -> line.startsWith("CHILD ")),
                "Launcher output was not drained after closing the inherited pipe");
        verifyExited(recorded);
    }

    private static void verifyCancellation() throws Exception {
        var recorded = new ConcurrentHashMap<String, ProcessHandle>();
        var attached = new CountDownLatch(1);
        var task = new FutureTask<>(() -> {
            try {
                MpjProcess.execute(fixtureProcess("stay"), Duration.ofSeconds(20), "owned-cancel",
                        MpjOutputLimits.DEFAULT, line -> {
                            recordPid(recorded, line);
                            if (recorded.containsKey("CHILD")) {
                                attached.countDown();
                            }
                        });
                return false;
            } catch (InterruptedException expected) {
                return true;
            }
        });
        Thread caller = new Thread(task, "mpj-cancellation-check");
        caller.setDaemon(true);
        caller.start();
        try {
            check(attached.await(5, TimeUnit.SECONDS), "The cancellation fixture did not start");
            caller.interrupt();
            check(task.get(5, TimeUnit.SECONDS), "Interrupted caller did not report cancellation");
            verifyExited(recorded);
        } finally {
            caller.interrupt();
            caller.join(3000);
        }
    }

    private static void verifyExited(ConcurrentHashMap<String, ProcessHandle> recorded) {
        check(recorded.keySet().containsAll(java.util.List.of("PARENT", "CHILD"))
                && recorded.values().stream().noneMatch(ProcessHandle::isAlive),
                "An owned parent or child survived cleanup: " + recorded);
    }

    static ProcessBuilder fixtureProcess(String mode) {
        return new ProcessBuilder(JAVA, "-cp", System.getProperty("java.class.path"), Parent.class.getName(), mode)
                .redirectErrorStream(true);
    }

    static void recordPid(ConcurrentHashMap<String, ProcessHandle> recorded, String line) {
        if (line.startsWith("PARENT ") || line.startsWith("CHILD ")) {
            String[] fields = line.split(" ");
            ProcessHandle.of(Long.parseLong(fields[1])).ifPresent(process -> recorded.put(fields[0], process));
        }
    }

    public static final class Parent {
        public static void main(String[] args) throws Exception {
            var child = new ProcessBuilder(JAVA, "-cp", System.getProperty("java.class.path"), Child.class.getName())
                    .inheritIO().start();
            System.out.println("PARENT " + ProcessHandle.current().pid());
            System.out.println("CHILD " + child.pid());
            if ("stay".equals(args[0])) {
                System.out.print("still running");
                System.out.flush();
                Thread.sleep(30_000);
            } else {
                Thread.sleep(300);
            }
        }
    }

    public static final class Child {
        public static void main(String[] args) throws Exception {
            Thread.sleep(30_000);
        }
    }

    static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
