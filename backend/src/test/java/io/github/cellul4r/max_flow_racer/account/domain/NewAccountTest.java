package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** An account that is about to be saved. */
class NewAccountTest {
    private static final Email EMAIL = Email.of("ann@school.com");
    private static final PasswordHash HASH = new PasswordHash("$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA");
    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    @Test
    void needsAnEmailAHashAndATime() {
        assertThrows(IllegalArgumentException.class, () -> new NewAccount(null, HASH, NOW));
        assertThrows(IllegalArgumentException.class, () -> new NewAccount(EMAIL, null, NOW));
        assertThrows(IllegalArgumentException.class, () -> new NewAccount(EMAIL, HASH, null));
    }
}
