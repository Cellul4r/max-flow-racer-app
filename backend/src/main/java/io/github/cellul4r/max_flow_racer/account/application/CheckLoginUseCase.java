package io.github.cellul4r.max_flow_racer.account.application;

import java.time.Clock;
import java.time.Instant;

import io.github.cellul4r.max_flow_racer.account.application.gateway.LoginsGateway;

/**
 * Whether a login is still valid, for something that stays open without
 * sending requests, such as a live connection (HOST-AUTH HA-4). Asking
 * doesn't count as activity; {@link #keepLoggedIn} does.
 */
public final class CheckLoginUseCase {
    private final LoginsGateway logins;
    private final Clock clock;

    public CheckLoginUseCase(LoginsGateway logins, Clock clock) {
        if (logins == null || clock == null) {
            throw new IllegalArgumentException("Checking a login needs the logins and the time");
        }
        this.logins = logins;
        this.clock = clock;
    }

    public boolean isLoggedIn(String loginId) {
        return isValidAt(clock.instant(), loginId);
    }

    /**
     * Starts the 30 minutes without activity again, and tells whether the
     * login is still valid. It never lasts longer than its 8 or 10 hours.
     */
    public boolean keepLoggedIn(String loginId) {
        Instant now = clock.instant();
        boolean valid = isValidAt(now, loginId);
        if (valid) {
            logins.activeAt(loginId, now);
        }
        return valid;
    }

    private boolean isValidAt(Instant now, String loginId) {
        return logins.find(loginId).filter(lifetime -> !lifetime.isOverAt(now)).isPresent();
    }
}
