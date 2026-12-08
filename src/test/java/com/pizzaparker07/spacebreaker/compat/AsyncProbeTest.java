package com.pizzaparker07.spacebreaker.compat;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The DH terrain probe must never block the thread that asks (the render thread), whatever the query does. */
class AsyncProbeTest {
    private static final long MS = 1_000_000L;

    @Test
    void aQueryThatNeverReturnsDoesNotBlockTheCaller() {
        List<String> told = new ArrayList<>();
        AsyncProbe probe = new AsyncProbe("test-probe-blocked", 1000 * MS, 200 * MS, told::add);
        CompletableFuture<Boolean> never = new CompletableFuture<>();
        long start = System.nanoTime();
        for (int i = 0; i < 1000; i++) {
            assertFalse(probe.get(AsyncProbe.key(i % 7, 3), never::join), "nothing is known yet");
        }
        assertTrue((System.nanoTime() - start) / MS < 500, "a thousand calls must return at once");
        sleep(300);
        long before = System.nanoTime();
        assertFalse(probe.get(AsyncProbe.key(1, 1), never::join));
        assertTrue((System.nanoTime() - before) / MS < 50, "still at once once the query hangs");
        assertTrue(probe.stuck(), "a query that never returns marks the probe stuck");
        assertEquals(1, told.size(), "told once");
        never.complete(false); // let the worker go
    }

    @Test
    void anAnswerArrivesForALaterCall() {
        AsyncProbe probe = new AsyncProbe("test-probe-answers", 1000 * MS, 2000 * MS, s -> { });
        long key = AsyncProbe.key(5, -9);
        assertFalse(probe.get(key, () -> true), "the first call starts the query and answers what is known");
        waitIdle(probe);
        assertTrue(probe.get(key, () -> true), "the answer is there for the next call");
    }

    @Test
    void onlyOneQueryIsInFlight() throws InterruptedException {
        AsyncProbe probe = new AsyncProbe("test-probe-one", 1000 * MS, 5000 * MS, s -> { });
        CountDownLatch release = new CountDownLatch(1);
        AtomicInteger started = new AtomicInteger();
        for (int i = 0; i < 20; i++) {
            probe.get(AsyncProbe.key(i, 0), () -> {
                started.incrementAndGet();
                try {
                    release.await(2, TimeUnit.SECONDS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
                return true;
            });
        }
        sleep(100);
        assertEquals(1, started.get(), "twenty keys, one query at a time");
        release.countDown();
    }

    @Test
    void resetForgetsAnswersAndRunsCleanUpOnTheWorker() throws InterruptedException {
        AsyncProbe probe = new AsyncProbe("test-probe-reset", 1000 * MS, 2000 * MS, s -> { });
        long key = AsyncProbe.key(0, 0);
        probe.get(key, () -> true);
        waitIdle(probe);
        assertTrue(probe.get(key, () -> true));
        CountDownLatch cleaned = new CountDownLatch(1);
        String[] thread = new String[1];
        probe.reset(() -> {
            thread[0] = Thread.currentThread().getName();
            cleaned.countDown();
        });
        assertFalse(probe.get(key, () -> false), "answers of the world left behind are gone");
        assertTrue(cleaned.await(1, TimeUnit.SECONDS));
        assertEquals("test-probe-reset", thread[0], "clean-up runs on the probe's own thread");
    }

    @Test
    void aStuckProbeStillCleansUpOnAnotherThread() throws InterruptedException {
        AsyncProbe probe = new AsyncProbe("test-probe-stuck-reset", 1000 * MS, 100 * MS, s -> { });
        CompletableFuture<Boolean> never = new CompletableFuture<>();
        probe.get(AsyncProbe.key(0, 0), never::join);
        sleep(200);
        probe.get(AsyncProbe.key(0, 0), never::join);
        assertTrue(probe.stuck());
        CountDownLatch cleaned = new CountDownLatch(1);
        probe.reset(cleaned::countDown);
        assertTrue(cleaned.await(1, TimeUnit.SECONDS), "clean-up must not wait behind the parked query");
        never.complete(false);
    }

    private static void waitIdle(AsyncProbe probe) {
        for (int i = 0; i < 200 && probe.busy(); i++) {
            sleep(5);
        }
        sleep(5);
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
