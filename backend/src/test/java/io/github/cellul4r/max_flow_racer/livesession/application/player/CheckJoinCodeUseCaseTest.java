package io.github.cellul4r.max_flow_racer.livesession.application.player;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.InvalidPlayerInputException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.JoinRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.OpenSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.JoinRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;

/** FR-003 step 1: before asking for a nickname, check that a game with this PIN can be joined. */
class CheckJoinCodeUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final CheckJoinCodeUseCase useCase = new CheckJoinCodeUseCase(participants);

    @Test
    void anOpenLobbyPasses() {
        launch(sessions, PIN);

        assertDoesNotThrow(() -> useCase.execute(PIN));
    }

    @Test
    void aPinThatIsNotSixDigitsAsksForThePin() {
        var error = assertThrows(InvalidPlayerInputException.class, () -> useCase.execute("4829"));

        assertEquals("Enter the 6-digit game PIN.", error.getMessage());
    }

    @Test
    void anUnknownPinFindsNoGame() {
        launch(sessions, PIN);

        var error = assertThrows(OpenSessionNotFoundException.class, () -> useCase.execute(OTHER_PIN));

        assertEquals("No open game with this PIN. Check the PIN on the screen.", error.getMessage());
        assertEquals(Optional.of("joinCode"), error.field());
    }

    @Test
    void aFinishedGameFindsNoGame() {
        var session = launch(sessions, PIN);
        sessions.changeState(session.id(), SessionState.FINISHED);

        assertThrows(OpenSessionNotFoundException.class, () -> useCase.execute(PIN));
    }

    @ParameterizedTest
    @EnumSource(value = SessionState.class, names = { "IN_ROUND", "BETWEEN_ROUNDS" })
    void aStartedGameRefusesNewPlayers(SessionState state) {
        var session = launch(sessions, PIN);
        sessions.changeState(session.id(), state);

        var error = assertThrows(JoinRefusedException.class, () -> useCase.execute(PIN));

        assertEquals(JoinRefusal.ALREADY_STARTED, error.reason());
        assertEquals("This game has already started, so new players can't join.", error.getMessage());
    }

    @Test
    void aFullGameRefusesNewPlayers() {
        launch(sessions, PIN);
        fill(Lobby.CAPACITY);

        var error = assertThrows(JoinRefusedException.class, () -> useCase.execute(PIN));

        assertEquals(JoinRefusal.FULL, error.reason());
        assertEquals("This game is full. It already has 25 players.", error.getMessage());
    }

    @Test
    void rejectsAMissingGateway() {
        assertThrows(IllegalArgumentException.class, () -> new CheckJoinCodeUseCase(null));
    }

    private void fill(int count) {
        for (int n = 1; n <= count; n++) {
            participants.join(new JoinCode(PIN), new NewParticipant(Nickname.of("Player " + n), Avatar.STAR,
                    token(1000 + n).digest(), LiveSessionUseCaseFixtures.NOW));
        }
    }
}
