package io.github.cellul4r.max_flow_racer.livesession.application.host;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.IdleGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseIdleGamesUseCase.IdleGames;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryEndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates.GameClosed;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * LS-8c: a game whose host's page stays open closes once no round has started
 * for 8 hours, but never while a round is running (owner, 2026-12-23).
 */
class CloseIdleGamesUseCaseTest {
    private static final Duration LIMIT = Duration.ofHours(8);
    private static final Instant TOO_LONG = NOW.plus(LIMIT);

    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final GameSession game = launch(sessions, "482915");

    /** The host watches their game the whole time, so the absence rule never applies. */
    @BeforeEach
    void theHostIsThere() {
        sessions.hostReturned(game.id(), HOST);
    }

    @Test
    void aForgottenLobbyClosesAfterEightHoursAndFreesItsPin() {
        assertEquals(new IdleGames(0, 0), tickAt(TOO_LONG.minusNanos(1)));
        assertEquals(SessionState.LOBBY, stored().state());

        assertEquals(new IdleGames(1, 0), tickAt(TOO_LONG));

        assertEquals(SessionState.FINISHED, stored().state());
        assertEquals(Optional.of(GameEndReason.OPEN_TOO_LONG), stored().endReason());
        assertEquals(Optional.of(TOO_LONG), stored().endedAt());
        assertEquals(Optional.empty(), sessions.openByCode(game.joinCode()));
    }

    @Test
    void everyoneHearsTheClosingOnceWithTheStandingsSoFar() {
        playRoundOne(NOW, NOW.plusSeconds(65));

        tickAt(NOW.plusSeconds(65).plus(LIMIT));
        assertEquals(new IdleGames(0, 0), tickAt(NOW.plusSeconds(66).plus(LIMIT)));

        assertEquals(List.of(new GameClosed(new GetGameResultsUseCase(new InMemoryEndedRounds(sessions), participants,
                participants).forHost(HOST, game.id()))), live.announced());
        assertEquals(1, stored().rounds().stream().filter(round -> round.isEnded()).count());
    }

    /** A lobby opened in the morning for an afternoon class must not close between their rounds. */
    @Test
    void theEightHoursStartAgainWhenARoundEnds() {
        Instant lateStart = TOO_LONG.minusSeconds(60);
        Instant roundEnd = TOO_LONG.plusSeconds(60);
        playRoundOne(lateStart, roundEnd);

        assertEquals(new IdleGames(0, 0), tickAt(roundEnd.plus(LIMIT).minusNanos(1)));
        assertEquals(new IdleGames(1, 0), tickAt(roundEnd.plus(LIMIT)));
    }

    @Test
    void aRunningRoundIsNeverCutShort() {
        sessions.store(stored().startRound(1, 3, NOW));

        assertEquals(new IdleGames(0, 0), tickAt(TOO_LONG.plus(LIMIT)));

        assertEquals(SessionState.IN_ROUND, stored().state());
        assertEquals(List.of(), live.announced());
    }

    /** The host presses Start between the search and the closing: the class keeps its game. */
    @Test
    void aRoundStartedJustAfterTheSearchKeepsTheGameOpen() {
        CloseIdleGamesUseCase raced = job(new StartingAfterTheSearch(), TOO_LONG);

        assertEquals(new IdleGames(0, 0), raced.execute());

        assertEquals(SessionState.IN_ROUND, stored().state());
        assertEquals(List.of(), live.announced());
    }

    @Test
    void aGameThatCannotBeClosedIsRetriedAndTheOthersStillClose() {
        GameSession other = launch(sessions, "777777");
        sessions.failToClose(game.id());

        assertEquals(new IdleGames(1, 1), tickAt(TOO_LONG));
        assertEquals(SessionState.LOBBY, stored().state());
        assertEquals(SessionState.FINISHED, sessions.byId(other.id()).orElseThrow().state());

        sessions.closingWorksAgain();
        assertEquals(new IdleGames(1, 0), tickAt(TOO_LONG.plusSeconds(1)));
    }

    @Test
    void needsItsCollaborators() {
        Clock clock = Clock.systemUTC();
        assertThrows(IllegalArgumentException.class, () -> new CloseIdleGamesUseCase(null, announcer(), clock));
        assertThrows(IllegalArgumentException.class, () -> new CloseIdleGamesUseCase(sessions, null, clock));
        assertThrows(IllegalArgumentException.class, () -> new CloseIdleGamesUseCase(sessions, announcer(), null));
    }

    private IdleGames tickAt(Instant now) {
        return job(sessions, now).execute();
    }

    private CloseIdleGamesUseCase job(IdleGamesGateway games, Instant now) {
        return new CloseIdleGamesUseCase(games, announcer(), Clock.fixed(now, ZoneOffset.UTC));
    }

    private GameClosedAnnouncer announcer() {
        return new GameClosedAnnouncer(new InMemoryEndedRounds(sessions), participants, live);
    }

    private void playRoundOne(Instant start, Instant end) {
        sessions.store(stored().startRound(1, 3, start));
        sessions.store(stored().endRound(1, RoundEndReason.HOST, end));
    }

    private GameSession stored() {
        return sessions.byId(game.id()).orElseThrow();
    }

    private final class StartingAfterTheSearch implements IdleGamesGateway {
        @Override
        public List<Long> findGamesIdleSince(Instant latest) {
            List<Long> found = sessions.findGamesIdleSince(latest);
            assertEquals(List.of(game.id()), found);
            sessions.store(stored().startRound(1, 3, TOO_LONG));
            return found;
        }

        @Override
        public boolean closeIfOpenTooLong(long gameId, Instant now) {
            return sessions.closeIfOpenTooLong(gameId, now);
        }
    }
}
