package io.github.cellul4r.max_flow_racer.livesession.application.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.junit.jupiter.api.Test;

/** LS-7d: what is stored and announced about one game's host happens one at a time; other games never wait. */
class HostPresenceLocksTest {
    private final HostPresenceLocks locks = new HostPresenceLocks();

    @Test
    void oneGameWaitsForItsLockWhileAnotherGoesOn() throws Exception {
        List<String> done = new CopyOnWriteArrayList<>();
        CountDownLatch holding = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(3);
        try {
            Future<?> first = threads.submit(() -> locks.withLock(1, () -> {
                holding.countDown();
                awaitQuietly(release);
                done.add("first");
            }));
            assertTrue(holding.await(10, TimeUnit.SECONDS));
            Future<?> second = threads.submit(() -> locks.withLock(1, () -> done.add("second")));

            threads.submit(() -> locks.withLock(2, () -> done.add("another game"))).get(10, TimeUnit.SECONDS);
            assertThrows(TimeoutException.class, () -> second.get(200, TimeUnit.MILLISECONDS));

            release.countDown();
            first.get(10, TimeUnit.SECONDS);
            second.get(10, TimeUnit.SECONDS);
        } finally {
            release.countDown();
            threads.shutdownNow();
        }
        assertEquals(List.of("another game", "first", "second"), done);
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
