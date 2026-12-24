package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** What the database keeps instead of a password. */
class PasswordHashTest {

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "blue-river7", "$argon2id$", "$argon2id$v=19 blue river7" })
    void refusesAnythingThatIsNotAHash(String text) {
        assertThrows(IllegalArgumentException.class, () -> new PasswordHash(text));
    }

    @Test
    void neverShowsItsValue() {
        String hash = "$argon2id$v=19$m=19456,t=2,p=1$c2FsdHNhbHQ$aGFzaGhhc2g";

        assertFalse(new PasswordHash(hash).toString().contains("argon2id"));
    }
}
