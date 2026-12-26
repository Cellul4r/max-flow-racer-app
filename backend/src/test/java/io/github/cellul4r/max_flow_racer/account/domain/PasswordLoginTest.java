package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;

import org.junit.jupiter.api.Test;

class PasswordLoginTest {
    private static final PasswordHash HASH = new PasswordHash("$argon2id$v=19$m=19456,t=2,p=1$c2FsdA$aGFzaA");
    private static final Account ACCOUNT =
            new Account(1, Email.of("ann@school.com"), Instant.parse("2026-12-25T10:00:00Z"), false);

    @Test
    void needsAnAccountAndAHash() {
        assertThrows(IllegalArgumentException.class, () -> new PasswordLogin(null, HASH));
        assertThrows(IllegalArgumentException.class, () -> new PasswordLogin(ACCOUNT, null));
    }
}
