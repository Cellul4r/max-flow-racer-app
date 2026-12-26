package io.github.cellul4r.max_flow_racer.livesession.application.round;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.clock;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.PIN;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundControlRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.player.JoinSessionUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedAvatarPicker;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ScriptedSeatTokenGenerator;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;

/** The host's start button, against in-memory sessions that ask the same domain rules as the database adapter. */
class StartRoundUseCaseTest {
    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final JoinSessionUseCase join = new JoinSessionUseCase(participants, participants,
            new ScriptedSeatTokenGenerator(), new ScriptedAvatarPicker(), clock(), new RecordingLiveUpdates());
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final StartRoundUseCase useCase = new StartRoundUseCase(sessions, clock(), live);
    private final GameSession game = launch(sessions, PIN);

    /** Round 1 runs for 5 minutes after its 5-second countdown, both counted from the clock's time. */
    @Test
    void startsTheFirstRoundsCountdownAtTheClockTime() {
        join.execute(PIN, "Alex", Optional.empty());

        GameSession started = useCase.execute(HOST, game.id(), 1);

        assertEquals(SessionState.IN_ROUND, started.state());
        assertEquals(RoundState.COUNTDOWN, started.rounds().get(0).state());
        assertEquals(Optional.of(new RoundTiming(NOW, NOW.plusSeconds(5), NOW.plusSeconds(5).plus(Duration.ofMinutes(5)))),
                started.rounds().get(0).timing());
        assertEquals(RoundState.PENDING, started.rounds().get(1).state());
        assertEquals(Optional.of(started), sessions.byId(game.id()));
    }

    /** LS-6c: everyone counts down to the same start, so the round and its times are announced. */
    @Test
    void theCountdownIsAnnouncedWithTheRoundsTimes() {
        join.execute(PIN, "Alex", Optional.empty());

        GameSession started = useCase.execute(HOST, game.id(), 1);

        assertEquals(List.of(new RecordingLiveUpdates.CountdownStarted(game.id(), started.rounds().get(0))),
                live.announced());
    }

    @Test
    void aRefusedStartIsNotAnnounced() {
        assertThrows(RoundControlRefusedException.class, () -> useCase.execute(HOST, game.id(), 1));
        assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(OTHER_HOST, game.id(), 1));

        assertEquals(List.of(), live.announced());
    }

    @Test
    void anotherHostsOrAMissingGameIsNotFound() {
        join.execute(PIN, "Alex", Optional.empty());

        assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(OTHER_HOST, game.id(), 1));
        assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(HOST, game.id() + 1, 1));
        assertEquals(Optional.of(game), sessions.byId(game.id()));
    }

    @Test
    void aRoundTheGameDoesNotHaveIsNotFound() {
        join.execute(PIN, "Alex", Optional.empty());

        var error = assertThrows(RoundNotFoundException.class, () -> useCase.execute(HOST, game.id(), 3));

        assertEquals("This game has no round with that number.", error.getMessage());
        assertEquals(Optional.of(game), sessions.byId(game.id()));
    }

    @Test
    void aGameWithoutPlayersWaits() {
        assertRefused(RoundControlRefusal.NO_PLAYERS, "Wait for at least one player to join.", 1);
    }

    @Test
    void roundsStartInOrder() {
        join.execute(PIN, "Alex", Optional.empty());

        assertRefused(RoundControlRefusal.NOT_NEXT_ROUND, "Rounds start in order. Start the next round instead.", 2);
    }

    @Test
    void aRunningRoundMustEndFirst() {
        join.execute(PIN, "Alex", Optional.empty());
        GameSession started = useCase.execute(HOST, game.id(), 1);

        var error = assertThrows(RoundControlRefusedException.class, () -> useCase.execute(HOST, game.id(), 2));

        assertEquals(RoundControlRefusal.ROUND_RUNNING, error.reason());
        assertEquals("A round is still running. End it before starting another one.", error.getMessage());
        assertEquals(Optional.of(started), sessions.byId(game.id()));
    }

    @Test
    void aFinishedGameStartsNothing() {
        join.execute(PIN, "Alex", Optional.empty());
        sessions.changeState(game.id(), SessionState.FINISHED);

        assertRefused(RoundControlRefusal.GAME_FINISHED, "This game has finished.", 1);
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    void rejectsInvalidIdsAndRoundNumbers(int invalid) {
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(invalid, game.id(), 1));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, invalid, 1));
        var round = assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, game.id(), invalid));
        assertEquals("Round number must be positive", round.getMessage());
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new StartRoundUseCase(null, clock(), live));
        assertThrows(IllegalArgumentException.class, () -> new StartRoundUseCase(sessions, null, live));
        assertThrows(IllegalArgumentException.class, () -> new StartRoundUseCase(sessions, clock(), null));
    }

    /** The start is refused with the reason's sentence, and the stored game is unchanged. */
    private void assertRefused(RoundControlRefusal reason, String message, int roundNumber) {
        GameSession before = sessions.byId(game.id()).orElseThrow();

        var error = assertThrows(RoundControlRefusedException.class,
                () -> useCase.execute(HOST, game.id(), roundNumber));

        assertEquals(reason, error.reason());
        assertEquals(message, error.getMessage());
        assertEquals(Optional.of(before), sessions.byId(game.id()));
    }
}
