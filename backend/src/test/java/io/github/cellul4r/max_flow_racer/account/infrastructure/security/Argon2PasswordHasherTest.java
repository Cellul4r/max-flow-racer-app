package io.github.cellul4r.max_flow_racer.account.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

import io.github.cellul4r.max_flow_racer.account.domain.Password;
import io.github.cellul4r.max_flow_racer.account.domain.PasswordHash;

class Argon2PasswordHasherTest {
    /** What OWASP asks of Argon2id at least: 1 thread, 19 MiB of memory (written in KiB) and 2 rounds. */
    private static final Argon2PasswordEncoder OWASP_MINIMUM = new Argon2PasswordEncoder(16, 32, 1, 19_456, 2);

    private final Argon2PasswordHasher hasher = new Argon2PasswordHasher();

    @Test
    void theHashFitsItsOwnPasswordAndNoOther() {
        PasswordHash hash = hasher.hash(Password.of("blue-river7"));

        assertTrue(OWASP_MINIMUM.matches("blue-river7", hash.value()));
        assertFalse(OWASP_MINIMUM.matches("blue-river8", hash.value()));
    }

    @Test
    void aPasswordMatchesItsOwnHashAndNoOther() {
        PasswordHash hash = hasher.hash(Password.of("blue-river7"));

        assertTrue(hasher.matches(Password.of("blue-river7"), hash));
        assertFalse(hasher.matches(Password.of("blue-river8"), hash));
    }

    @Test
    void theHashIsAtLeastAsStrongAsOwaspAsks() {
        PasswordHash hash = hasher.hash(Password.of("blue-river7"));

        assertFalse(OWASP_MINIMUM.upgradeEncoding(hash.value()));
    }

    @Test
    void needsAPassword() {
        assertThrows(IllegalArgumentException.class, () -> hasher.hash(null));
    }

    @Test
    void needsAPasswordAndAHashToCompare() {
        Password password = Password.of("blue-river7");

        assertThrows(IllegalArgumentException.class, () -> hasher.matches(null, new PasswordHash("$argon2id$hash")));
        assertThrows(IllegalArgumentException.class, () -> hasher.matches(password, null));
    }
}
