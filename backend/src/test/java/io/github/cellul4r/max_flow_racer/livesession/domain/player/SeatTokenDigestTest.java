package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** What the database stores instead of the seat token: 64 lowercase hex characters. */
class SeatTokenDigestTest {
    private static final String DIGEST = "ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0";

    @Test
    void keepsA64CharacterLowercaseHexDigest() {
        assertEquals(DIGEST, new SeatTokenDigest(DIGEST).value());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            "ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd", // 63
            "ea866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd00", // 65
            "EA866A757E4C38BABFA8127CBE9A409D3E1F93A00FF1488FF735FCF917AFFFD0", // upper case
            "ga866a757e4c38babfa8127cbe9a409d3e1f93a00ff1488ff735fcf917afffd0" })
    void rejectsAnythingElse(String value) {
        var exception = assertThrows(IllegalArgumentException.class, () -> new SeatTokenDigest(value));
        // raise Exception if the value is not a 64-character lowercase hex string
        assertEquals("Seat token digest must be 64 lowercase hex characters", exception.getMessage());
    }
}
