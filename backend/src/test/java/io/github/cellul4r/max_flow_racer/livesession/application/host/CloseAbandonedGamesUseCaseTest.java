package io.github.cellul4r.max_flow_racer.livesession.application.host;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.launch;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AbandonedGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.AwayHost;
import io.github.cellul4r.max_flow_racer.livesession.application.host.CloseAbandonedGamesUseCase.AbandonedGames;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryEndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryGameSessionRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.InMemoryParticipantRepository;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates.GameClosed;
import io.github.cellul4r.max_flow_racer.livesession.application.support.RecordingLiveUpdates.HostAway;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * LS-7d: players are told once when their host has been away for 2 minutes,
 * and after 5 more the game closes, but never while a round is running
 * (FR-106 to FR-109; owner, 2026-12-22). The host of a launched game is away
 * from {@code NOW} until they first watch it.
 */
class CloseAbandonedGamesUseCaseTest {
    private static final Instant SUSPENDS = NOW.plus(Duration.ofMinutes(2));
    private static final Instant CLOSES = NOW.plus(Duration.ofMinutes(7));

    private final InMemoryGameSessionRepository sessions = new InMemoryGameSessionRepository();
    private final InMemoryParticipantRepository participants = new InMemoryParticipantRepository(sessions);
    private final RecordingLiveUpdates live = new RecordingLiveUpdates();
    private final HostPresenceLocks locks = new HostPresenceLocks();
    private final TickingClock clock = new TickingClock();
    private final GameSession game = launch(sessions, "482915");
    private final CloseAbandonedGamesUseCase job = job(sessions);

    @Test
    void nothingHappensDuringTheGrace() {
        assertEquals(new AbandonedGames(0, 0, 0), tickAt(SUSPENDS.minusNanos(1)));

        assertEquals(List.of(), live.announced());
        assertEquals(game, stored());
    }

    @Test
    void playersAreToldOnceWhenTheGraceEnds() {
        assertEquals(new AbandonedGames(1, 0, 0), tickAt(SUSPENDS));
        assertEquals(new AbandonedGames(0, 0, 0), tickAt(SUSPENDS.plusSeconds(1)));
        assertEquals(new AbandonedGames(0, 0, 0), tickAt(CLOSES.minusNanos(1)));

        assertEquals(List.of(new HostAway(game.id(), HostAbsence.since(NOW))), live.announced());
        assertEquals(game, stored(), "telling players changes nothing in the game");
    }

    @Test
    void aNewAbsenceIsToldAgain() {
        tickAt(SUSPENDS);
        sessions.hostReturned(game.id(), HOST);
        Instant leftAgain = SUSPENDS.plusSeconds(30);
        sessions.hostLeft(game.id(), HOST, leftAgain);

        tickAt(leftAgain.plus(HostAbsence.GRACE));

        assertEquals(List.of(new HostAway(game.id(), HostAbsence.since(NOW)),
                new HostAway(game.id(), HostAbsence.since(leftAgain))), live.announced());
    }

    @Test
    void aLobbyWhoseHostNeverReturnsClosesAfterSevenMinutesAndFreesItsPin() {
        tickAt(SUSPENDS);

        assertEquals(new AbandonedGames(0, 1, 0), tickAt(CLOSES));

        assertEquals(SessionState.FINISHED, stored().state());
        assertEquals(Optional.of(GameEndReason.HOST_LEFT), stored().endReason());
        assertEquals(Optional.of(CLOSES), stored().endedAt());
        assertEquals(Optional.empty(), sessions.openByCode(game.joinCode()));
        assertEquals(closedGame(), live.announced().getLast());
        assertEquals(new AbandonedGames(0, 0, 0), tickAt(CLOSES.plusSeconds(1)), "it closes once");
        assertEquals(2, live.announced().size());
    }

    @Test
    void aGameFirstSeenWhenDueIsClosedWithoutTellingPlayersToWait() {
        tickAt(CLOSES.plusSeconds(60));

        assertEquals(1, live.announced().size());
        assertEquals(closedGame(), live.announced().getFirst());
    }

    @Test
    void closingBetweenRoundsKeepsTheRoundsPlayed() {
        startRound(1, NOW);
        endRound(1, NOW.plusSeconds(65));
        GameSession betweenRounds = stored();

        tickAt(CLOSES);

        assertEquals(betweenRounds.rounds(), stored().rounds());
        assertEquals(Optional.of(GameEndReason.HOST_LEFT), stored().endReason());
    }

    /** The round has started and not been ended, so it is still running at 7:00 (owner, 2026-12-22). */
    @Test
    void aRunningRoundIsNeverCutShortAndTheGameClosesOnceItEnds() {
        startRound(1, NOW);
        tickAt(CLOSES);
        tickAt(CLOSES.plusSeconds(1));

        assertEquals(SessionState.IN_ROUND, stored().state());
        assertEquals(List.of(new HostAway(game.id(), HostAbsence.since(NOW))), live.announced(),
                "players are told to wait once, even past the 7 minutes");

        endRound(1, CLOSES.plusSeconds(30));
        assertEquals(new AbandonedGames(0, 1, 0), tickAt(CLOSES.plusSeconds(31)));
        assertEquals(Optional.of(GameEndReason.HOST_LEFT), stored().endReason());
    }

    @Test
    void aGameWhoseLastRoundEndsWhileTheHostIsAwayIsCompleted() {
        startRound(1, NOW);
        endRound(1, NOW.plusSeconds(65));
        startRound(2, NOW.plusSeconds(70));
        endRound(2, CLOSES.plusSeconds(30));

        assertEquals(new AbandonedGames(0, 0, 0), tickAt(CLOSES.plusSeconds(31)));

        assertEquals(Optional.of(GameEndReason.COMPLETED), stored().endReason());
        assertEquals(List.of(), live.announced());
    }

    @Test
    void aHostWhoReturnsInTimeKeepsTheirGame() {
        tickAt(SUSPENDS);
        sessions.hostReturned(game.id(), HOST);

        assertEquals(new AbandonedGames(0, 0, 0), tickAt(CLOSES.plusSeconds(1)));

        assertEquals(SessionState.LOBBY, stored().state());
    }

    /** Otherwise players would hear "back" and then "away", and wait for a host who is there. */
    @Test
    void aHostWhoReturnsJustAfterTheSearchIsNotAnnouncedAsAway() {
        CloseAbandonedGamesUseCase raced = job(new ReturningAfterTheSearch());
        clock.now = SUSPENDS;

        assertEquals(new AbandonedGames(0, 0, 0), raced.execute());

        assertEquals(List.of(), live.announced());
    }

    @Test
    void aHostWhoReturnsJustBeforeTheClosingKeepsTheirGame() {
        CloseAbandonedGamesUseCase raced = job(new ReturningAfterTheSearch());
        clock.now = CLOSES;

        assertEquals(new AbandonedGames(0, 0, 0), raced.execute());

        assertEquals(SessionState.LOBBY, stored().state());
        assertEquals(List.of(), live.announced());
    }

    @Test
    void aGameThatCannotBeClosedIsRetriedAndTheOthersStillClose() {
        GameSession other = launch(sessions, "777777");
        sessions.failToClose(game.id());

        assertEquals(new AbandonedGames(0, 1, 1), tickAt(CLOSES));
        assertEquals(SessionState.LOBBY, stored().state());
        assertEquals(SessionState.FINISHED, sessions.byId(other.id()).orElseThrow().state());

        sessions.closingWorksAgain();
        assertEquals(new AbandonedGames(0, 1, 0), tickAt(CLOSES.plusSeconds(1)));
    }

    @Test
    void needsItsCollaborators() {
        GameClosedAnnouncer announcer = announcer();
        assertThrows(IllegalArgumentException.class,
                () -> new CloseAbandonedGamesUseCase(null, locks, live, announcer, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new CloseAbandonedGamesUseCase(sessions, null, live, announcer, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new CloseAbandonedGamesUseCase(sessions, locks, null, announcer, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new CloseAbandonedGamesUseCase(sessions, locks, live, null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> new CloseAbandonedGamesUseCase(sessions, locks, live, announcer, null));
    }

    private AbandonedGames tickAt(Instant now) {
        clock.now = now;
        return job.execute();
    }

    private CloseAbandonedGamesUseCase job(AbandonedGamesGateway games) {
        return new CloseAbandonedGamesUseCase(games, locks, live, announcer(), clock);
    }

    private GameClosedAnnouncer announcer() {
        return new GameClosedAnnouncer(new InMemoryEndedRounds(sessions), participants, live);
    }

    private GameClosed closedGame() {
        return new GameClosed(new GetGameResultsUseCase(new InMemoryEndedRounds(sessions), participants, participants)
                .forHost(HOST, game.id()));
    }

    private void startRound(int roundNumber, Instant at) {
        sessions.store(stored().startRound(roundNumber, 3, at));
    }

    private void endRound(int roundNumber, Instant at) {
        sessions.store(stored().endRound(roundNumber, RoundEndReason.HOST, at));
    }

    private GameSession stored() {
        return sessions.byId(game.id()).orElseThrow();
    }

    /** The host comes back between the job finding their game and acting on it. */
    private final class ReturningAfterTheSearch implements AbandonedGamesGateway {
        @Override
        public List<AwayHost> findHostsAwaySince(Instant latest) {
            List<AwayHost> found = sessions.findHostsAwaySince(latest);
            sessions.hostReturned(game.id(), HOST);
            return found;
        }

        @Override
        public boolean isStillAway(AwayHost host) {
            return sessions.isStillAway(host);
        }

        @Override
        public boolean closeIfDue(long gameId, Instant now) {
            return sessions.closeIfDue(gameId, now);
        }
    }

    /** The job keeps what it has announced between ticks, so one job sees the time move. */
    private static final class TickingClock extends Clock {
        private Instant now = NOW;

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
