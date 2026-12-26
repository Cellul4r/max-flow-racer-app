package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * The secret in a player's seat cookie: 32 random bytes as 43 base64url
 * characters. Only its SHA-256 digest is stored (NFR-020, NFR-025).
 */
class SeatTokenTest {
    static final String TOKEN = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";

    @Test
    void keepsA43CharacterBase64UrlToken() {
        assertEquals(TOKEN, new SeatToken(TOKEN).value());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh", // 42
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8A", // 44
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh=", // padding
            "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh+", // base64, not base64url
            " AECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8" })
    void rejectsAnythingElse(String value) {
        var exception = assertThrows(IllegalArgumentException.class, () -> new SeatToken(value));

        assertEquals("Seat token must be 43 base64url characters", exception.getMessage());
    }

    @Test
    void digestIsTheSha256OfTheTokenInLowercaseHex() {
        assertEquals(new SeatTokenDigest("ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0"),
                new SeatToken(TOKEN).digest());
    }

    @Test
    void differentTokensHaveDifferentDigests() {
        assertEquals(new SeatTokenDigest("0f007385b6f9d4b7eeb2748605afe1a984a0a3bfa3f014d09e2a784ce9e5cd1a"),
                new SeatToken("A".repeat(43)).digest());
    }

    @Test
    void toStringNeverShowsTheSecret() {
        String text = new SeatToken(TOKEN).toString();

        assertFalse(text.contains(TOKEN));
        assertEquals("SeatToken[value=<hidden>]", text);
    }
}
