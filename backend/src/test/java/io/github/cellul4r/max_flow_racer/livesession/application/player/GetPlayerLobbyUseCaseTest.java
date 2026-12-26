package io.github.cellul4r.max_flow_racer.livesession.application.player;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;

/** A player's lobby view: their own seat, the game's title and state, and everyone in the game. */
class GetPlayerLobbyUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), new RecordingLiveUpdates());
    private final GetPlayerLobbyUseCase useCase = new GetPlayerLobbyUseCase(participants, participants);
    private final GameSession game = launch(sessions, PIN);

    @Test
    void showsMyOwnSeatTheGameAndEveryPlayerInJoinOrder() {
        var alex = join.execute(PIN, "Alex", Optional.empty()).participant();
        var ben = join.execute(PIN, "Ben", Optional.empty()).participant();

        PlayerLobby lobby = useCase.execute(cookie(2));

        assertEquals(new PlayerSeat(ben, TITLE, SessionState.LOBBY, game.rounds(), game.hostAbsence(),
                Optional.empty()), lobby.me());
        assertEquals(List.of(alex, ben), lobby.players());
    }

    @Test
    void playersOfAnotherGameNeverAppear() {
        launch(sessions, OTHER_PIN);
        join.execute(OTHER_PIN, "Elsewhere", Optional.empty());
        var alex = join.execute(PIN, "Alex", Optional.empty()).participant();

        assertEquals(List.of(alex), useCase.execute(cookie(2)).players());
    }

    @Test
    void showsTheGameStateOnceItHasStarted() {
        join.execute(PIN, "Alex", Optional.empty());
        sessions.changeState(game.id(), SessionState.IN_ROUND);

        assertEquals(SessionState.IN_ROUND, useCase.execute(cookie(1)).me().sessionState());
    }

    @Test
    void noCookieMeansNotInTheGame() {
        var error = assertThrows(SeatNotFoundException.class, () -> useCase.execute(Optional.empty()));

        assertEquals("You're not in this game. Enter the game PIN to join.", error.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = { "garbage", "0000000000000000000000000000000000000000099" })
    void aBrokenOrUnknownCookieMeansNotInTheGame(String cookie) {
        assertThrows(SeatNotFoundException.class, () -> useCase.execute(Optional.of(cookie)));
    }

    @Test
    void aRemovedPlayersCookieStopsWorking() {
        var alex = join.execute(PIN, "Alex", Optional.empty()).participant();
        participants.removeFromLobby(game.id(), HOST, alex.id(), NOW);

        assertThrows(SeatNotFoundException.class, () -> useCase.execute(cookie(1)));
    }

    @Test
    void rejectsMissingGateways() {
        assertThrows(IllegalArgumentException.class, () -> new GetPlayerLobbyUseCase(null, participants));
        assertThrows(IllegalArgumentException.class, () -> new GetPlayerLobbyUseCase(participants, null));
    }
}
