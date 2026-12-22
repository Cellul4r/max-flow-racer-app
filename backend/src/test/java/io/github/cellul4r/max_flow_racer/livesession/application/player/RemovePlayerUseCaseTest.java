package io.github.cellul4r.max_flow_racer.livesession.application.player;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.ParticipantNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/** FR-034: the host removes a player from the lobby; their seat cookie stops working. */
class RemovePlayerUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), live);
    private final RemovePlayerUseCase useCase = new RemovePlayerUseCase(participants, clock(), live);
    private final GameSession game = launch(sessions, PIN);
    private final Participant alex = join.execute(PIN, "Alex", Optional.empty()).participant();

    @Test
    void removesThePlayerAtTheClockTime() {
        useCase.execute(HOST, game.id(), alex.id());

        assertEquals(List.of(), participants.findActiveBySession(game.id()));
        assertEquals(Optional.of(NOW), participants.removedAt(alex.id()));
        assertEquals(Optional.empty(), participants.findActiveSeat(token(1).digest()));
    }

    @Test
    void theRemovalIsAnnounced() {
        useCase.execute(HOST, game.id(), alex.id());

        assertEquals(new RecordingLiveUpdates.PlayerRemoved(game.id(), alex.id()), live.announced().getLast());
    }

    @Test
    void aRefusedRemovalIsNotAnnounced() {
        int joinedOnly = live.announced().size();

        assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(OTHER_HOST, game.id(), alex.id()));
        sessions.changeState(game.id(), SessionState.IN_ROUND);
        assertThrows(NotInLobbyException.class, () -> useCase.execute(HOST, game.id(), alex.id()));

        assertEquals(joinedOnly, live.announced().size());
    }

    @Test
    void theRemovedPlayersNicknameAndPlaceAreFreeAgain() {
        useCase.execute(HOST, game.id(), alex.id());

        JoinedSeat again = join.execute(PIN, "Alex", cookie(1));

        assertTrue(again.created());
    }

    @Test
    void anAlreadyRemovedPlayerIsNotFound() {
        useCase.execute(HOST, game.id(), alex.id());

        var error = assertThrows(ParticipantNotFoundException.class,
                () -> useCase.execute(HOST, game.id(), alex.id()));

        assertEquals("That player has already left or was removed.", error.getMessage());
    }

    @Test
    void aPlayerOfAnotherGameIsNotFound() {
        var other = launch(sessions, OTHER_PIN);
        var elsewhere = join.execute(OTHER_PIN, "Ben", Optional.empty()).participant();

        assertThrows(ParticipantNotFoundException.class, () -> useCase.execute(HOST, game.id(), elsewhere.id()));
        assertEquals(List.of(elsewhere), participants.findActiveBySession(other.id()));
    }

    @Test
    void anotherHostsGameLooksMissing() {
        assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(OTHER_HOST, game.id(), alex.id()));
        assertEquals(List.of(alex), participants.findActiveBySession(game.id()));
    }

    @Test
    void playersCanOnlyBeRemovedInTheLobby() {
        sessions.changeState(game.id(), SessionState.IN_ROUND);

        var error = assertThrows(NotInLobbyException.class, () -> useCase.execute(HOST, game.id(), alex.id()));

        assertEquals("You can only remove players before the first round starts.", error.getMessage());
        assertEquals(List.of(alex), participants.findActiveBySession(game.id()));
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, -1 })
    void rejectsInvalidIds(long invalid) {
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(invalid, game.id(), alex.id()));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, invalid, alex.id()));
        var participant = assertThrows(InvalidSessionRequestException.class,
                () -> useCase.execute(HOST, game.id(), invalid));
        assertEquals("Participant ID must be positive", participant.getMessage());
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new RemovePlayerUseCase(null, clock(), live));
        assertThrows(IllegalArgumentException.class, () -> new RemovePlayerUseCase(participants, null, live));
        assertThrows(IllegalArgumentException.class, () -> new RemovePlayerUseCase(participants, clock(), null));
    }
}
