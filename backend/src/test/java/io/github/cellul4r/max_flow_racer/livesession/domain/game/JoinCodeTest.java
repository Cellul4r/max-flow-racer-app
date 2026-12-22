package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A join code is a 6-digit PIN, like Kahoot or Wayground; a leading 0 is part
 * of the code.
 */
class JoinCodeTest {

    @ParameterizedTest
    @ValueSource(strings = { "000000", "012345", "482915", "999999" })
    void keepsASixDigitPinExactlyAsGiven(String pin) {
        // JoinCode pass the value through unchanged, and exposes it via value()
        assertEquals(pin, new JoinCode(pin).value());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "12345", "0012345", "1234567", "12A456", " 123456", "123456 ", "-12345",
            "１２３４５６" })
    void rejectsAnythingElse(String value) {
        // JoinCode should reject any value that is not a 6-digit PIN
        var exception = assertThrows(IllegalArgumentException.class, () -> new JoinCode(value));

        assertEquals("Join code must be 6 digits", exception.getMessage());
    }
}
