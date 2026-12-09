package cybershield;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;

public final class MpjProcessTreeChecks {
    private static final String JAVA = Path.of(System.getProperty("java.home"), "bin", "java").toString();

    public static void main(String[] args) throws Exception {
        var recorded = new ConcurrentHashMap<String, ProcessHandle>();
        try {
            MpjProcess.execute(fixtureProcess("stay"), Duration.ofMillis(1800), "owned-process-tree",
                    MpjOutputLimits.DEFAULT, line -> recordPid(recorded, line));
            throw new AssertionError("Stalled parent did not time out");
        } catch (IOException expected) {
            check(expected.getMessage().contains("process timeout"), "Wrong timeout diagnostic: " + expected);
        }
        check(recorded.keySet().containsAll(java.util.List.of("PARENT", "CHILD"))
                && recorded.values().stream().noneMatch(ProcessHandle::isAlive),
                "An owned parent or child survived the deadline: " + recorded);
        System.out.println("PASS: MPJ process deadline cleaned up the observed owned process tree.");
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
