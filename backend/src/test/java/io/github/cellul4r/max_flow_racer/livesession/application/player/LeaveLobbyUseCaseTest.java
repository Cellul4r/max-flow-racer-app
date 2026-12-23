package io.github.cellul4r.max_flow_racer.livesession.application.player;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinLobbyGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinResult;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.JoinCode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Lobby;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.NewParticipant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/** FR-113: a player leaves the lobby by themselves; their place and nickname are free again. */
class LeaveLobbyUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), live);
    private final LeaveLobbyUseCase useCase = new LeaveLobbyUseCase(participants, participants, clock(), live);
    private final GameSession game = launch(sessions, PIN);
    private final Participant alex = join.execute(PIN, "Alex", Optional.empty()).participant();
    private final Participant bo = join.execute(PIN, "Bo", Optional.empty()).participant();
    private final int joinedOnly = live.announced().size();

    @Test
    void freesThePlaceAtTheClockTimeAndTheSeatCookieStopsWorking() {
        useCase.execute(cookie(1));

        assertEquals(List.of(bo), participants.findActiveBySession(game.id()));
        assertEquals(Optional.of(NOW), participants.removedAt(alex.id()));
        assertEquals(Optional.empty(), participants.findActiveSeat(token(1).digest()));
    }

    @Test
    void someoneElseCanTakeTheNickname() {
        useCase.execute(cookie(1));

        assertTrue(join.execute(PIN, "alex", Optional.empty()).created());
    }

    @Test
    void leavingIsAnnouncedOnceHoweverOftenItIsAsked() {
        useCase.execute(cookie(1));
        useCase.execute(cookie(1));

        assertEquals(joinedOnly + 1, live.announced().size());
        assertEquals(new RecordingLiveUpdates.PlayerLeft(game.id(), alex.id()), live.announced().getLast());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "not a token", "ZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZZ"})
    void aBrokenOrUnknownCookieHasNothingToLeave(String cookie) {
        useCase.execute(Optional.of(cookie));
        useCase.execute(Optional.empty());

        assertEquals(List.of(alex, bo), participants.findActiveBySession(game.id()));
        assertEquals(joinedOnly, live.announced().size());
    }

    /** They stay in the results, like any player who dropped out (FR-037, FR-103). */
    @ParameterizedTest
    @EnumSource(value = SessionState.class, names = "LOBBY", mode = EnumSource.Mode.EXCLUDE)
    void playersCanOnlyLeaveInTheLobby(SessionState started) {
        sessions.changeState(game.id(), started);

        var refused = assertThrows(NotInLobbyException.class, () -> useCase.execute(cookie(1)));

        assertEquals("You can only leave before the first round starts.", refused.getMessage());
        assertEquals(List.of(alex, bo), participants.findActiveBySession(game.id()));
        assertEquals(joinedOnly, live.announced().size());
    }

    /** The seat was found in the lobby, but the host's start got the game's lock first. */
    @Test
    void aFirstRoundStartingAtTheSameMomentKeepsThePlayer() {
        var leaving = leavingJustAfter(() -> sessions.changeState(game.id(), SessionState.IN_ROUND));

        assertThrows(NotInLobbyException.class, () -> leaving.execute(cookie(1)));

        assertEquals(List.of(alex, bo), participants.findActiveBySession(game.id()));
        assertEquals(joinedOnly, live.announced().size());
    }

    /** They are out, as they wanted, and the removal is announced by the host's own command. */
    @Test
    void theHostRemovingThePlayerAtTheSameMomentLeavesNothingToDo() {
        var leaving = leavingJustAfter(() -> participants.removeFromLobby(game.id(), HOST, alex.id(), NOW));

        leaving.execute(cookie(1));

        assertEquals(List.of(bo), participants.findActiveBySession(game.id()));
        assertEquals(joinedOnly, live.announced().size());
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class,
                () -> new LeaveLobbyUseCase(null, participants, clock(), live));
        assertThrows(IllegalArgumentException.class,
                () -> new LeaveLobbyUseCase(participants, null, clock(), live));
        assertThrows(IllegalArgumentException.class,
                () -> new LeaveLobbyUseCase(participants, participants, null, live));
        assertThrows(IllegalArgumentException.class,
                () -> new LeaveLobbyUseCase(participants, participants, clock(), null));
    }

    /** A door at which something else gets in between finding the seat and freeing it. */
    private LeaveLobbyUseCase leavingJustAfter(Runnable somethingElse) {
        var door = new JoinLobbyGateway() {
            @Override
            public Optional<Lobby> findOpenLobby(JoinCode code) {
                return participants.findOpenLobby(code);
            }

            @Override
            public JoinResult join(JoinCode code, NewParticipant seat) {
                return participants.join(code, seat);
            }

            @Override
            public boolean leaveLobby(long sessionId, long participantId, Instant leftAt) {
                somethingElse.run();
                return participants.leaveLobby(sessionId, participantId, leftAt);
            }
        };
        return new LeaveLobbyUseCase(door, participants, clock(), live);
    }
}
