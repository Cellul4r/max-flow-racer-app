package io.github.cellul4r.max_flow_racer.account.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/** Each test has one place, and a hasher that keeps it busy with the slow password until the test lets it finish. */
class LimitedPasswordHasherTest {
    private static final Password SLOW = Password.of("slow-river7");
    private static final Password NEXT = Password.of("next-river8");
    private static final PasswordHash HASH = new PasswordHash("$test$hash");
    private static final Duration SHORT = Duration.ofMillis(50);
    private static final Duration LONG = Duration.ofSeconds(10);

    private final List<Password> hashed = new CopyOnWriteArrayList<>();
    private final CountDownLatch slowStarted = new CountDownLatch(1);
    private final CountDownLatch slowMayFinish = new CountDownLatch(1);
    private final ExecutorService threads = Executors.newFixedThreadPool(2);

    @AfterEach
    void stopThreads() {
        threads.shutdownNow();
    }

    @Test
    void refusesAPasswordWhenEveryPlaceStaysTaken() throws Exception {
        var limited = new LimitedPasswordHasher(hasher(this::hash), 1, SHORT);
        Future<PasswordHash> slow = startSlowOne(limited);

        assertThrows(PasswordHasherBusyException.class, () -> limited.hash(NEXT));

        slowMayFinish.countDown();
        assertEquals(HASH, slow.get(10, TimeUnit.SECONDS));
        assertEquals(List.of(SLOW), hashed);
    }

    /** Someone who guesses passwords can't use up the memory either. */
    @Test
    void checkingAPasswordNeedsAPlaceToo() throws Exception {
        var limited = new LimitedPasswordHasher(hasher(this::hash), 1, SHORT);
        Future<PasswordHash> slow = startSlowOne(limited);

        assertThrows(PasswordHasherBusyException.class, () -> limited.matches(NEXT, HASH));

        slowMayFinish.countDown();
        slow.get(10, TimeUnit.SECONDS);
        assertTrue(limited.matches(NEXT, HASH));
    }

    @Test
    void someoneWhoWaitsGetsTheirTurnWhenAPlaceIsFree() throws Exception {
        var limited = new LimitedPasswordHasher(hasher(this::hash), 1, LONG);
        startSlowOne(limited);

        Future<PasswordHash> next = threads.submit(() -> limited.hash(NEXT));

        assertThrows(TimeoutException.class, () -> next.get(200, TimeUnit.MILLISECONDS), "it must wait");
        slowMayFinish.countDown();
        assertEquals(HASH, next.get(10, TimeUnit.SECONDS));
    }

    @Test
    void aFailedHashGivesItsPlaceBack() {
        var limited = new LimitedPasswordHasher(hasher(this::failForTheSlowOne), 1, SHORT);
        assertThrows(IllegalStateException.class, () -> limited.hash(SLOW));

        assertEquals(HASH, limited.hash(NEXT));
    }

    /** The server stops its threads when it shuts down; code further out must still see that. */
    @Test
    void aStoppedThreadStopsWaitingAndStaysMarkedAsStopped() throws Exception {
        var limited = new LimitedPasswordHasher(hasher(this::hash), 1, LONG);
        startSlowOne(limited);
        Thread.currentThread().interrupt();

        assertThrows(PasswordHasherBusyException.class, () -> limited.hash(NEXT));

        assertTrue(Thread.interrupted());
        assertEquals(List.of(SLOW), hashed);
    }

    @Test
    void needsAHasherAPlaceAndAWait() {
        assertThrows(IllegalArgumentException.class, () -> new LimitedPasswordHasher(null, 1, SHORT));
        assertThrows(IllegalArgumentException.class, () -> new LimitedPasswordHasher(hasher(this::hash), 0, SHORT));
        assertThrows(IllegalArgumentException.class, () -> new LimitedPasswordHasher(hasher(this::hash), 1, null));
    }

    /** Returns once the slow password has the only place. */
    private Future<PasswordHash> startSlowOne(LimitedPasswordHasher limited) throws InterruptedException {
        Future<PasswordHash> slow = threads.submit(() -> limited.hash(SLOW));
        assertTrue(slowStarted.await(10, TimeUnit.SECONDS));
        return slow;
    }

    /** Checking a password does the same work as hashing it, as with a real hasher. */
    private static PasswordHasher hasher(Function<Password, PasswordHash> work) {
        return new PasswordHasher() {
            @Override
            public PasswordHash hash(Password password) {
                return work.apply(password);
            }

            @Override
            public boolean matches(Password password, PasswordHash hash) {
                return work.apply(password).equals(hash);
            }
        };
    }

    private PasswordHash hash(Password password) {
        hashed.add(password);
        if (password.equals(SLOW)) {
            slowStarted.countDown();
            awaitQuietly(slowMayFinish);
        }
        return HASH;
    }

    private PasswordHash failForTheSlowOne(Password password) {
        if (password.equals(SLOW)) {
            throw new IllegalStateException("The hash failed");
        }
        return HASH;
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            latch.await(10, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
