package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;

/** How long a login lasts (owner, 2026-12-26). Ann logged in at eight in the morning. */
class LoginLifetimeTest {
    private static final Instant EIGHT = Instant.parse("2026-12-26T08:00:00Z");

    private final LoginLifetime login = new LoginLifetime(EIGHT, false);

    @Test
    void aLoginEndsAfterThirtyMinutesWithoutActivity() {
        assertEquals(Duration.ofMinutes(30), LoginLifetime.WITHOUT_ACTIVITY);
    }

    @Test
    void anActiveLoginEndsAfterEightHoursAndNotAMomentEarlier() {
        assertEquals(Instant.parse("2026-12-26T16:00:00Z"), login.endsAt());
        assertFalse(login.isOverAt(Instant.parse("2026-12-26T15:59:59.999Z")));
        assertTrue(login.isOverAt(Instant.parse("2026-12-26T16:00:00Z")));
    }

    @Test
    void anExtendedLoginEndsAfterTenHours() {
        LoginLifetime extended = login.extend();

        assertEquals(Instant.parse("2026-12-26T18:00:00Z"), extended.endsAt());
        assertFalse(extended.isOverAt(Instant.parse("2026-12-26T17:59:59.999Z")));
        assertTrue(extended.isOverAt(Instant.parse("2026-12-26T18:00:00Z")));
    }

    /** Otherwise someone at a computer left open could stay logged in forever. */
    @Test
    void aLoginCanBeExtendedOnce() {
        assertTrue(login.canExtend());

        LoginLifetime extended = login.extend();

        assertFalse(extended.canExtend());
        assertEquals(extended, extended.extend());
    }

    @Test
    void needsAStart() {
        assertThrows(IllegalArgumentException.class, () -> new LoginLifetime(null, false));
    }
}
