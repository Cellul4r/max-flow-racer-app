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
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundControlRefusedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundTiming;

/** The host's "Start now" during a countdown, against in-memory sessions that ask the same domain rules. */
class SkipCountdownUseCaseTest {
    private static final Instant TWO_SECONDS_AGO = NOW.minusSeconds(2);

    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final SkipCountdownUseCase useCase = new SkipCountdownUseCase(sessions, clock(), live);
    private final GameSession game = launch(sessions, PIN);

    @Test
    void theRoundStartsAtTheClockTimeAndEveryoneHearsItsNewTimes() {
        countdownStartedAt(TWO_SECONDS_AGO);

        GameSession started = useCase.execute(HOST, game.id(), 1);

        assertEquals(RoundState.ACTIVE, started.rounds().get(0).state());
        assertEquals(Optional.of(new RoundTiming(TWO_SECONDS_AGO, NOW, NOW.plus(Duration.ofMinutes(5)))),
                started.rounds().get(0).timing());
        assertEquals(Optional.of(started), sessions.byId(game.id()));
        assertEquals(List.of(new RecordingLiveUpdates.CountdownSkipped(game.id(), started.rounds().get(0))),
                live.announced());
    }

    /** A click in the last moment: the round has started, which is what the host wanted. */
    @Test
    void aCountdownThatIsAlreadyOverKeepsItsTimesAndNobodyIsTold() {
        GameSession running = countdownStartedAt(NOW.minusSeconds(6));

        assertEquals(running, useCase.execute(HOST, game.id(), 1));

        assertEquals(Optional.of(running), sessions.byId(game.id()));
        assertEquals(List.of(), live.announced());
    }

    @Test
    void aRoundThatIsNotCountingDownIsRefusedAndNobodyIsTold() {
        var error = assertThrows(RoundControlRefusedException.class, () -> useCase.execute(HOST, game.id(), 1));

        assertEquals(RoundControlRefusal.ROUND_NOT_STARTED, error.reason());
        assertThrows(RoundNotFoundException.class, () -> useCase.execute(HOST, game.id(), 3));
        assertEquals(Optional.of(game), sessions.byId(game.id()));
        assertEquals(List.of(), live.announced());
    }

    @Test
    void anotherHostsOrAMissingGameIsNotFound() {
        GameSession countingDown = countdownStartedAt(TWO_SECONDS_AGO);

        assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(OTHER_HOST, game.id(), 1));
        assertThrows(GameSessionNotFoundException.class, () -> useCase.execute(HOST, game.id() + 1, 1));
        assertEquals(Optional.of(countingDown), sessions.byId(game.id()));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    void rejectsInvalidIdsAndRoundNumbers(int invalid) {
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(invalid, game.id(), 1));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, invalid, 1));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.execute(HOST, game.id(), invalid));
    }

    @Test
    void rejectsMissingDependencies() {
        assertThrows(IllegalArgumentException.class, () -> new SkipCountdownUseCase(null, clock(), live));
        assertThrows(IllegalArgumentException.class, () -> new SkipCountdownUseCase(sessions, null, live));
        assertThrows(IllegalArgumentException.class, () -> new SkipCountdownUseCase(sessions, clock(), null));
    }

    private GameSession countdownStartedAt(Instant start) {
        sessions.countPlayersWith(id -> 1);
        return sessions.startRound(game.id(), HOST, 1, start).sessionOrThrow();
    }
}
