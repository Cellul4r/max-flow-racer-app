package io.github.cellul4r.max_flow_racer.account.infrastructure.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

/** The stamp on the login cookie. Only a server that knows the secret can make it. */
class CookieSignatureTest {
    private static final String SECRET = "a-secret-with-32-characters-0001";

    private final CookieSignature signature = new CookieSignature(SECRET);

    @Test
    void whatItSignedIsReadBack() {
        assertEquals(Optional.of("login-1"), signature.read(signature.sign("login-1")));
    }

    /** Someone who copies a login's ID from the database has the ID, but not the signature. */
    @ParameterizedTest
    @ValueSource(strings = {"login-1", "login-1.", "login-1.made-up", ".", ""})
    void aValueWithoutItsSignatureIsRefused(String madeUp) {
        assertEquals(Optional.empty(), signature.read(madeUp));
    }

    @Test
    void aSignatureFitsOnlyItsOwnValue() {
        String signed = signature.sign("login-1");

        assertEquals(Optional.empty(), signature.read(signed.replace("login-1", "login-2")));
    }

    @Test
    void aSignatureMadeWithAnotherSecretIsRefused() {
        var otherServer = new CookieSignature("a-secret-with-32-characters-0002");

        assertEquals(Optional.empty(), signature.read(otherServer.sign("login-1")));
    }

    /** A short secret could be guessed. The error helps whoever starts the server, and never shows the secret. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "a-secret-with-31-characters-001", "                                "})
    void aMissingOrShortSecretIsRefused(String secret) {
        var error = assertThrows(IllegalArgumentException.class, () -> new CookieSignature(secret));

        assertTrue(error.getMessage().contains("LOGIN_COOKIE_SECRET"), error.getMessage());
        assertTrue(error.getMessage().contains("openssl rand -hex 32"), error.getMessage());
    }
}
