package io.github.cellul4r.max_flow_racer.livesession.application.error;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

import java.util.Optional;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.JoinCodeUnavailableException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.LaunchConfigurationNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.InvalidPlayerInputException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.JoinRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.OpenSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.ParticipantNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundControlRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NicknameProblem;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;

/**
 * Every live-session error: its category (the handler turns it into an HTTP
 * status), the exact sentence the frontend shows, and the input it belongs
 * under. Changing a sentence is a deliberate change to this table.
 */
class LiveSessionExceptionsTest {

    static Stream<Arguments> everyError() {
        return Stream.of(
                // 400: the player or host sent something unusable
                row(new InvalidSessionRequestException("Session ID must be positive"), InvalidInputException.class,
                        "Session ID must be positive", null),
                row(InvalidPlayerInputException.joinCode(), InvalidInputException.class,
                        "Enter the 6-digit game PIN.", "joinCode"),
                row(InvalidPlayerInputException.nickname(NicknameProblem.EMPTY), InvalidInputException.class,
                        "Enter a nickname.", "nickname"),
                row(InvalidPlayerInputException.nickname(NicknameProblem.TOO_LONG), InvalidInputException.class,
                        "Your nickname can be at most 15 characters.", "nickname"),
                row(InvalidPlayerInputException.nickname(NicknameProblem.CONTROL_CHARACTER),
                        InvalidInputException.class, "Your nickname can't contain line breaks or tabs.", "nickname"),
                row(InvalidPlayerInputException.avatarMissing(), InvalidInputException.class,
                        "Choose an avatar.", "avatar"),
                // 401: no seat cookie that works
                row(new SeatNotFoundException(), SeatRequiredException.class,
                        "You're not in this game. Enter the game PIN to join.", null),
                // 404: nothing to find
                row(new OpenSessionNotFoundException(), NotFoundException.class,
                        "No open game with this PIN. Check the PIN on the screen.", "joinCode"),
                row(new GameSessionNotFoundException(), NotFoundException.class,
                        "We couldn't find that game session.", null),
                row(new LaunchConfigurationNotFoundException(), NotFoundException.class,
                        "We couldn't find that game configuration.", null),
                row(new ParticipantNotFoundException(), NotFoundException.class,
                        "That player has already left or was removed.", null),
                row(new RoundNotFoundException(), NotFoundException.class,
                        "This game has no round with that number.", null),
                // 409: allowed in general, but not now
                row(new JoinRefusedException(JoinRefusal.ALREADY_STARTED), ConflictException.class,
                        "This game has already started, so new players can't join.", "joinCode"),
                row(new JoinRefusedException(JoinRefusal.FULL), ConflictException.class,
                        "This game is full. It already has 50 players.", "joinCode"),
                row(new JoinRefusedException(JoinRefusal.NICKNAME_TAKEN), ConflictException.class,
                        "Someone in this game already has that nickname. Try another one.", "nickname"),
                row(NotInLobbyException.forAvatarChange(), ConflictException.class,
                        "You can only change your avatar before the game starts.", null),
                row(NotInLobbyException.forRemoval(), ConflictException.class,
                        "You can only remove players before the first round starts.", null),
                row(new RoundControlRefusedException(RoundControlRefusal.ROUND_RUNNING), ConflictException.class,
                        "A round is still running. End it before starting another one.", null),
                // 503: try again later
                row(new JoinCodeUnavailableException(), UnavailableException.class,
                        "We couldn't create a join code. Please try again.", null));
    }

    @ParameterizedTest
    @MethodSource("everyError")
    void hasItsCategorySentenceAndField(LiveSessionException error, Class<? extends LiveSessionException> category,
            String message, String field) {
        assertInstanceOf(category, error);
        assertEquals(message, error.getMessage());
        assertEquals(Optional.ofNullable(field), error.field());
    }

    @Test
    void aRoundControlRefusalKeepsItsReason() {
        assertEquals(RoundControlRefusal.NO_PLAYERS,
                new RoundControlRefusedException(RoundControlRefusal.NO_PLAYERS).reason());
    }

    @Test
    void aJoinRefusalKeepsItsReason() {
        assertEquals(JoinRefusal.FULL, new JoinRefusedException(JoinRefusal.FULL).reason());
    }

    private static Arguments row(LiveSessionException error, Class<? extends LiveSessionException> category,
            String message, String field) {
        return Arguments.of(error, category, message, field);
    }
}
