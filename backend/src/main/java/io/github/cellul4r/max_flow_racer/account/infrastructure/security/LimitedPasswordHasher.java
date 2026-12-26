package io.github.cellul4r.max_flow_racer.account.infrastructure.security;

import java.time.Duration;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import io.github.cellul4r.max_flow_racer.account.application.error.PasswordHasherBusyException;
import io.github.cellul4r.max_flow_racer.account.application.gateway.PasswordHasher;
import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

/**
 * Lets only a few passwords be hashed or checked at the same time by the
 * hasher inside it. Each Argon2id hash, and each check against one, needs a lot of memory, so without a limit many
 * requests together could use up the memory of the server. The others wait in
 * order, and are refused after the longest wait so they do not pile up.
 */
public final class LimitedPasswordHasher implements PasswordHasher {
    private final PasswordHasher hasher;
    private final Semaphore places;
    private final Duration longestWait;

    public LimitedPasswordHasher(PasswordHasher hasher, int limit, Duration longestWait) {
        if (hasher == null || limit < 1 || longestWait == null) {
            throw new IllegalArgumentException("A limited hasher needs a hasher, at least one place and a wait");
        }
        this.hasher = hasher;
        this.places = new Semaphore(limit, true);
        this.longestWait = longestWait;
    }

    @Override
    public PasswordHash hash(Password password) {
        return inAPlace(() -> hasher.hash(password));
    }

    @Override
    public boolean matches(Password password, PasswordHash hash) {
        return inAPlace(() -> hasher.matches(password, hash));
    }

    private <T> T inAPlace(Supplier<T> work) {
        if (!getsAPlaceInTime()) {
            throw new PasswordHasherBusyException();
        }
        try {
            return work.get();
        } finally {
            places.release();
        }
    }

    private boolean getsAPlaceInTime() {
        try {
            return places.tryAcquire(longestWait.toMillis(), TimeUnit.MILLISECONDS);
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
