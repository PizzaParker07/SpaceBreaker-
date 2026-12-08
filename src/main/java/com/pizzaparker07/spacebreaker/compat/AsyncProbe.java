package com.pizzaparker07.spacebreaker.compat;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * Yes/no questions to another mod that may block (Distant Horizons' terrain queries wait on a future inside the
 * call), asked off the calling thread: {@link #get} never blocks. It answers from what is known about a key right away
 * (false when nothing is known yet) and, when that answer is older than {@code freshNanos}, starts one query on a
 * single daemon thread; the answer lands for the next call. At most one query is in flight. A query that has not
 * returned after {@code stuckNanos} marks the probe stuck: no more queries are started (the worker may never come
 * back) and {@code onStuck} is told once; known answers are still served.
 *
 * <p>No Minecraft classes, so it can be tested on its own.
 */
public final class AsyncProbe {
    private record Answer(boolean found, long at) {
    }

    private final ExecutorService worker;
    private final String workerName;
    private final long freshNanos;
    private final long stuckNanos;
    private final Consumer<String> onStuck;
    private final Map<Long, Answer> answers = new ConcurrentHashMap<>();
    private volatile long inFlightSince = -1L;
    private volatile int generation;
    private volatile boolean stuck;

    public AsyncProbe(String threadName, long freshNanos, long stuckNanos, Consumer<String> onStuck) {
        this.freshNanos = freshNanos;
        this.stuckNanos = stuckNanos;
        this.onStuck = onStuck;
        this.workerName = threadName;
        this.worker = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, threadName);
            t.setDaemon(true);
            return t;
        });
    }

    /**
     * The last known answer for {@code key} (false if none), at once. If it is missing or stale and no query is in
     * flight, {@code query} is started on the worker thread for it.
     */
    public boolean get(long key, BooleanSupplier query) {
        Answer known = answers.get(key);
        long now = System.nanoTime();
        long since = inFlightSince;
        if (since >= 0) {
            if (!stuck && now - since > stuckNanos) {
                stuck = true;
                onStuck.accept("a query has not returned after " + (now - since) / 1_000_000L + " ms; asking no more");
            }
        } else if (!stuck && (known == null || now - known.at() > freshNanos)) {
            start(key, query, now);
        }
        return known != null && known.found();
    }

    private void start(long key, BooleanSupplier query, long now) {
        int gen = generation;
        inFlightSince = now;
        try {
            worker.execute(() -> {
                boolean found = false;
                try {
                    found = query.getAsBoolean();
                } catch (RuntimeException | LinkageError e) {
                    found = false;
                } finally {
                    if (gen == generation) {
                        answers.put(key, new Answer(found, System.nanoTime()));
                    }
                    inFlightSince = -1L;
                }
            });
        } catch (java.util.concurrent.RejectedExecutionException e) {
            inFlightSince = -1L;
        }
    }

    /**
     * Forgets every answer (another world) and runs {@code onWorker} on the worker thread after whatever is in flight,
     * for clean-up that belongs there (closing a cache the queries use); on a stuck probe it runs on a thread of its own.
     * A stuck probe stays stuck.
     */
    public void reset(Runnable onWorker) {
        generation++;
        answers.clear();
        if (onWorker == null) {
            return;
        }
        if (stuck) {
            // the worker is parked for good: clean up on a thread of its own instead of queueing behind it
            Thread t = new Thread(onWorker, workerName + " clean-up");
            t.setDaemon(true);
            t.start();
            return;
        }
        try {
            worker.execute(onWorker);
        } catch (java.util.concurrent.RejectedExecutionException ignored) {
            // shut down
        }
    }

    /** Whether a query never came back. */
    public boolean stuck() {
        return stuck;
    }

    /** Whether a query is running right now. */
    public boolean busy() {
        return inFlightSince >= 0;
    }

    /** Packs a column area into a key. */
    public static long key(int a, int b) {
        return ((long) a << 32) ^ (b & 0xFFFFFFFFL);
    }
}
