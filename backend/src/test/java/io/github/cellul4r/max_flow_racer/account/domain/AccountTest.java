package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** A saved account. */
class AccountTest {
    private static final Email EMAIL = Email.of("ann@school.com");
    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    @Test
    void needsAPositiveIdAnEmailAndATime() {
        assertThrows(IllegalArgumentException.class, () -> new Account(0, EMAIL, NOW, false));
        assertThrows(IllegalArgumentException.class, () -> new Account(1, null, NOW, false));
        assertThrows(IllegalArgumentException.class, () -> new Account(1, EMAIL, null, false));
    }
}
