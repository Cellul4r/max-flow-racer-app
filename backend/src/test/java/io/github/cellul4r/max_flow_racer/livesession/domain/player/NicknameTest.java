package io.github.cellul4r.max_flow_racer.livesession.domain.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

/** A nickname is 1 to 15 characters after trimming, like Kahoot's (FR-003). */
class NicknameTest {

    @ParameterizedTest
    @ValueSource(strings = { "A", "Alex", "Ada Lovelace", "123456789012345", "ผู้เล่น", "😀 rocket" })
    void keepsANicknameOf1To15Characters(String name) {
        assertEquals(name, Nickname.of(name).value());
    }

    @Test
    void trimsSpacesAroundTheNickname() {
        assertEquals("Alex", Nickname.of("  Alex  ").value());
    }

    @Test
    void countsAnEmojiAsOneCharacter() {
        // 15 emoji are 30 UTF-16 chars but 15 characters.
        String fifteenEmoji = "😀".repeat(15);

        assertEquals(fifteenEmoji, Nickname.of(fifteenEmoji).value());
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   ", "1234567890123456", " " })
    void rejectsAMissingBlankOrTooLongNickname(String name) {
        var exception = assertThrows(IllegalArgumentException.class, () -> Nickname.of(name));

        assertEquals("Nickname must be 1 to 15 characters", exception.getMessage());
    }

    @Test
    void rejectsSixteenEmoji() {
        assertThrows(IllegalArgumentException.class, () -> Nickname.of("😀".repeat(16)));
    }

    @ParameterizedTest
    @ValueSource(strings = { "Al\nex", "Al\tex", "Al\u0000ex", "Al\u007Fex" })
    void rejectsControlCharactersInside(String name) {
        var exception = assertThrows(IllegalArgumentException.class, () -> Nickname.of(name));

        assertEquals("Nickname must not contain control characters", exception.getMessage());
    }

    @Test
    void theConstructorRefusesUntrimmedValuesSoOnlyOfCanTrim() {
        assertThrows(IllegalArgumentException.class, () -> new Nickname(" Alex"));
    }

    @Test
    void sameAsIgnoresCase() {
        assertTrue(Nickname.of("Alex").sameAs(Nickname.of("aLEX")));
        assertFalse(Nickname.of("Alex").sameAs(Nickname.of("Alexa")));
    }

    @Test
    void equalityKeepsTheCaseAsTyped() {
        assertFalse(Nickname.of("Alex").equals(Nickname.of("alex")));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "   ", " " })
    void problemWithAMissingOrBlankNicknameIsEmpty(String name) {
        assertEquals(Optional.of(NicknameProblem.EMPTY), Nickname.problemWith(name));
    }

    @Test
    void problemWithMoreThan15CharactersIsTooLong() {
        assertEquals(Optional.of(NicknameProblem.TOO_LONG), Nickname.problemWith("1234567890123456"));
        assertEquals(Optional.of(NicknameProblem.TOO_LONG), Nickname.problemWith("😀".repeat(16)));
    }

    @ParameterizedTest
    @ValueSource(strings = { "Al\nex", "Al\tex" })
    void problemWithALineBreakOrTabIsAControlCharacter(String name) {
        assertEquals(Optional.of(NicknameProblem.CONTROL_CHARACTER), Nickname.problemWith(name));
    }

    @ParameterizedTest
    @ValueSource(strings = { "Alex", "  Alex  ", "123456789012345", "😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀" })
    void aValidNicknameHasNoProblem(String name) {
        assertEquals(Optional.empty(), Nickname.problemWith(name));
    }

    @Test
    void eachProblemHasAPlayerFacingSentence() {
        // the frontend shows these sentences as they are
        assertEquals("Enter a nickname.", NicknameProblem.EMPTY.message());
        assertEquals("Your nickname can be at most 15 characters.", NicknameProblem.TOO_LONG.message());
        assertEquals("Your nickname can't contain line breaks or tabs.",
                NicknameProblem.CONTROL_CHARACTER.message());
    }
}
