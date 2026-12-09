package cybershield;

import java.util.ArrayDeque;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/** Delivers progress independently of the reader that drains the process pipe. */
final class MpjOutputObserver implements Consumer<String>, AutoCloseable {
    private static final int QUEUE_CAPACITY = 256;
    private static final long FINISH_GRACE_NANOS = TimeUnit.MILLISECONDS.toNanos(250);

    private final ArrayDeque<String> pending = new ArrayDeque<>();
    private final Consumer<String> callback;
    private final Thread delivery;
    private volatile Throwable failure;
    private boolean inputFinished;
    private boolean closed;
    private boolean stalled;
    private long droppedLines;

    MpjOutputObserver(Consumer<String> callback) {
        this.callback = callback;
        delivery = new Thread(this::deliver, "CyberShield-MPJ-observer");
        delivery.setDaemon(true);
        delivery.start();
    }

    @Override
    public synchronized void accept(String line) {
        if (closed || pending.size() == QUEUE_CAPACITY) {
            droppedLines++;
        } else {
            pending.addLast(line);
            notifyAll();
        }
    }

    private synchronized String next() throws InterruptedException {
        while (!closed && !inputFinished && pending.isEmpty()) {
            wait();
        }
        return closed ? null : pending.pollFirst();
    }

    private void deliver() {
        try {
            String line;
            while ((line = next()) != null) {
                callback.accept(line);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch (RuntimeException | Error rejected) {
            failure = rejected;
        } finally {
            discardPending();
        }
    }

    void finish(long remainingNanos) throws InterruptedException {
        synchronized (this) {
            inputFinished = true;
            notifyAll();
        }
        long grace = Math.min(remainingNanos, FINISH_GRACE_NANOS);
        if (grace > 0) {
            TimeUnit.NANOSECONDS.timedJoin(delivery, grace);
        }
        stalled = delivery.isAlive();
        if (stalled) {
            close();
        }
    }

    Throwable failure() {
        return failure;
    }

    synchronized MpjOutputStats stats(MpjOutputStats retained) {
        return new MpjOutputStats(retained.droppedLines(), retained.droppedBytes(), retained.truncatedLines(),
                droppedLines, stalled);
    }

    private synchronized void discardPending() {
        closed = true;
        droppedLines += pending.size();
        pending.clear();
        notifyAll();
    }

    @Override
    public void close() {
        discardPending();
        delivery.interrupt();
    }
}
