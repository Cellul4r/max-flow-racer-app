package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.security.SecureRandom;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** The secret in a link: 32 random bytes as 43 base64url characters. Only its SHA-256 is saved (NFR-020). */
class LinkTokenTest {
    private static final String TOKEN = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";

    @Test
    void readsTheSecretOfALink() {
        assertEquals(TOKEN, LinkToken.read(TOKEN).orElseThrow().value());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh", // 42
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8A", // 44
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh+"}) // base64, not base64url
    void anythingElseIsNoSecret(String raw) {
        assertEquals(Optional.empty(), LinkToken.read(raw));
        assertThrows(IllegalArgumentException.class, () -> new LinkToken(raw));
    }

    @Test
    void theDigestIsItsSha256() {
        assertEquals(new LinkTokenDigest("ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0"),
                new LinkToken(TOKEN).digest());
    }

    @Test
    void everyLinkGetsItsOwn() {
        var random = new SecureRandom();

        assertNotEquals(LinkToken.random(random), LinkToken.random(random));
    }

    @Test
    void neverShowsTheSecretInALog() {
        assertEquals("LinkToken[value=<hidden>]", new LinkToken(TOKEN).toString());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"ea866a75", "EA866A757E4C38BABFA8127CBE9A409D3E1F93A00FF1488FF735FCF917AFFFD0"})
    void aDigestHas64LowercaseHexCharacters(String value) {
        assertThrows(IllegalArgumentException.class, () -> new LinkTokenDigest(value));
    }
}
