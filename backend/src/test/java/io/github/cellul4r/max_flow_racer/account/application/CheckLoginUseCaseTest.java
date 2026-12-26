package io.github.cellul4r.max_flow_racer.account.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.account.application.gateway.LoginsGateway;
import io.github.cellul4r.max_flow_racer.account.domain.LoginLifetime;

/** Whether a login is still valid when no request asks (HOST-AUTH HA-4). */
class CheckLoginUseCaseTest {
    private static final Instant NOW = Instant.parse("2026-12-26T18:00:00Z");
    private static final Duration ALMOST_EIGHT_HOURS = Duration.ofHours(8).minusSeconds(1);

    private final Map<String, LoginLifetime> saved = new HashMap<>();
    private final Map<String, Instant> lastActive = new HashMap<>();
    private final LoginsGateway logins = new LoginsGateway() {
        @Override
        public Optional<LoginLifetime> find(String loginId) {
            return Optional.ofNullable(saved.get(loginId));
        }

        @Override
        public void activeAt(String loginId, Instant now) {
            lastActive.put(loginId, now);
        }
    };
    private final CheckLoginUseCase check = new CheckLoginUseCase(logins, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void aLoginIsValidForEightHours() {
        startedAgo("early", ALMOST_EIGHT_HOURS, false);
        startedAgo("late", Duration.ofHours(8), false);

        assertTrue(check.isLoggedIn("early"));
        assertFalse(check.isLoggedIn("late"));
    }

    @Test
    void anExtendedLoginIsValidForTenHours() {
        startedAgo("early", Duration.ofHours(8), true);
        startedAgo("late", Duration.ofHours(10), true);

        assertTrue(check.isLoggedIn("early"));
        assertFalse(check.isLoggedIn("late"));
    }

    @Test
    void aLoginThatEndedIsNotValid() {
        assertFalse(check.isLoggedIn("ended"));
        assertFalse(check.keepLoggedIn("ended"));
        assertEquals(Map.of(), lastActive);
    }

    @Test
    void askingIsNoActivity() {
        startedAgo("login", Duration.ofHours(1), false);

        check.isLoggedIn("login");

        assertEquals(Map.of(), lastActive);
    }

    @Test
    void keepingALoginCountsAsActivityNow() {
        startedAgo("login", ALMOST_EIGHT_HOURS, false);

        assertTrue(check.keepLoggedIn("login"));

        assertEquals(Map.of("login", NOW), lastActive);
    }

    @Test
    void noLoginIsKeptLongerThanItsHours() {
        startedAgo("login", Duration.ofHours(8), false);

        assertFalse(check.keepLoggedIn("login"));

        assertEquals(Map.of(), lastActive);
    }

    @Test
    void needsTheLoginsAndTheTime() {
        assertThrows(IllegalArgumentException.class, () -> new CheckLoginUseCase(null, Clock.systemUTC()));
        assertThrows(IllegalArgumentException.class, () -> new CheckLoginUseCase(logins, null));
    }

    private void startedAgo(String loginId, Duration ago, boolean extended) {
        saved.put(loginId, new LoginLifetime(NOW.minus(ago), extended));
    }
}
