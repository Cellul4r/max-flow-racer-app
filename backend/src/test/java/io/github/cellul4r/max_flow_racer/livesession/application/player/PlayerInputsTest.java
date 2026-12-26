package io.github.cellul4r.max_flow_racer.livesession.application.player;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.InvalidPlayerInputException;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;

/** Raw player input becomes domain values, or a sentence under the input that was wrong. */
class PlayerInputsTest {
    private static final String TOKEN = "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8";

    @Test
    void readsASixDigitPin() {
        assertEquals(new JoinCode("042719"), PlayerInputs.joinCode("042719"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = { "42719", "04271a", " 042719" })
    void aPinThatIsNotSixDigitsAsksForTheSixDigitPin(String pin) {
        var error = assertThrows(InvalidPlayerInputException.class, () -> PlayerInputs.joinCode(pin));

        assertEquals("Enter the 6-digit game PIN.", error.getMessage());
        assertEquals(Optional.of("joinCode"), error.field());
    }

    @Test
    void readsAndTrimsANickname() {
        assertEquals(Nickname.of("Alex"), PlayerInputs.nickname("  Alex "));
    }

    @Test
    void anEmptyNicknameAsksForOne() {
        assertNicknameError("   ", "Enter a nickname.");
    }

    @Test
    void aLongNicknameSaysTheLimit() {
        assertNicknameError("1234567890123456", "Your nickname can be at most 15 characters.");
    }

    @Test
    void aNicknameWithATabSaysWhy() {
        assertNicknameError("Al\tex", "Your nickname can't contain line breaks or tabs.");
    }

    @Test
    void keepsAGivenAvatar() {
        assertEquals(Avatar.STAR, PlayerInputs.avatar(Avatar.STAR));
    }

    @Test
    void aMissingAvatarAsksForOne() {
        var error = assertThrows(InvalidPlayerInputException.class, () -> PlayerInputs.avatar(null));

        assertEquals("Choose an avatar.", error.getMessage());
        assertEquals(Optional.of("avatar"), error.field());
    }

    @Test
    void aSeatCookieBecomesItsDigest() {
        assertEquals(Optional.of(new SeatToken(TOKEN).digest()), PlayerInputs.seatDigest(Optional.of(TOKEN)));
    }

    /** A broken cookie means "no seat", never an error, so the player can still join. */
    @ParameterizedTest
    @ValueSource(strings = { "", "not-a-token", "AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=" })
    void aMalformedSeatCookieIsNoSeat(String cookie) {
        assertEquals(Optional.empty(), PlayerInputs.seatDigest(Optional.of(cookie)));
    }

    @Test
    void noSeatCookieIsNoSeat() {
        assertEquals(Optional.empty(), PlayerInputs.seatDigest(Optional.empty()));
    }

    private static void assertNicknameError(String nickname, String sentence) {
        var error = assertThrows(InvalidPlayerInputException.class, () -> PlayerInputs.nickname(nickname));

        assertEquals(sentence, error.getMessage());
        assertEquals(Optional.of("nickname"), error.field());
    }
}
