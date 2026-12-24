package io.github.cellul4r.max_flow_racer.account.domain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** The password a host chooses: 8 to 128 characters with a number and a special character. */
class PasswordTest {

    @ParameterizedTest
    @NullAndEmptySource
    void saysWhenThePasswordIsMissing(String typed) {
        assertEquals(Optional.of(PasswordProblem.MISSING), Password.validate(typed));
    }

    @Test
    void refusesFewerThan8Characters() {
        assertEquals(Optional.of(PasswordProblem.TOO_WEAK), Password.validate("abcde1!"));
    }

    @Test
    void countsAnEmojiAsOneCharacter() {
        // 7 characters, but 9 in Java's own count.
        assertEquals(Optional.of(PasswordProblem.TOO_WEAK), Password.validate("abc1!😀😀"));
    }

    @Test
    void refusesAPasswordWithoutANumber() {
        assertEquals(Optional.of(PasswordProblem.TOO_WEAK), Password.validate("abcdefg!"));
    }

    @Test
    void refusesAPasswordWithoutASpecialCharacter() {
        assertEquals(Optional.of(PasswordProblem.TOO_WEAK), Password.validate("abcdefg1"));
    }

    /** The Thai text has two vowel marks, which are not letters in Java, but nobody would call them special. */
    @ParameterizedTest
    @ValueSource(strings = { "สวัสดี12", "abc defg1" })
    void doesNotCountAVowelMarkOrASpaceAsSpecial(String typed) {
        assertEquals(Optional.of(PasswordProblem.TOO_WEAK), Password.validate(typed));
    }

    @ParameterizedTest
    @ValueSource(strings = { "abcdef1!", "blue-river7", "รหัสผ่าน1!" })
    void accepts8CharactersWithANumberAndASpecialCharacter(String typed) {
        assertEquals(Optional.empty(), Password.validate(typed));
    }

    @Test
    void acceptsAtMost128Characters() {
        assertEquals(Optional.empty(), Password.validate("1!" + "a".repeat(126)));
        assertEquals(Optional.of(PasswordProblem.TOO_LONG), Password.validate("1!" + "a".repeat(127)));
    }

    /** Keyboards send é as one character or as e and an accent; both must open the same account. */
    @Test
    void treatsTheTwoWaysToWriteALetterAsOnePassword() {
        assertEquals(Password.of("caf\u00e9-river7"), Password.of("cafe\u0301-river7"));
    }

    @Test
    void keepsSpacesAsTheyWereTyped() {
        assertEquals(" blue river7! ", Password.of(" blue river7! ").value());
    }

    @Test
    void neverShowsItsValue() {
        assertFalse(Password.of("blue-river7").toString().contains("blue-river7"));
    }

    @Test
    void neverHoldsAWeakPasswordNorRepeatsItInTheError() {
        var refused = assertThrows(IllegalArgumentException.class, () -> Password.of("blue-river"));

        assertFalse(refused.getMessage().contains("blue-river"));
    }

    @Test
    void theConstructorRefusesAPasswordThatOfWouldChange() {
        assertThrows(IllegalArgumentException.class, () -> new Password("cafe\u0301-river7"));
    }
}
