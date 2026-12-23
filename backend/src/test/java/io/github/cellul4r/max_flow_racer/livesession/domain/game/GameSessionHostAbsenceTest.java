package io.github.cellul4r.max_flow_racer.livesession.domain.game;

import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.CODE;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.CONFIGURATION;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.NOW;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.SETTINGS;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.WHISTLE;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.lobbyGame;
import static io.github.cellul4r.max_flow_racer.livesession.domain.LiveSessionDomainFixtures.pendingRounds;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.RoundSchedule;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * A game whose host goes away (FR-104 to FR-109): it keeps running, waits
 * through the grace and suspension, and closes gracefully only once no round
 * is running. A closed game is FINISHED with end reason HOST_LEFT and keeps
 * the rounds it played.
 */
class GameSessionHostAbsenceTest {

    private static final int PLAYERS = 3;
    private static final Instant LEFT = WHISTLE.plusSeconds(60);
    private static final Instant CLOSE_DUE = LEFT.plus(Duration.ofMinutes(7));
    /** Round 1 of the fixture game runs 5 minutes after its 5-second countdown. */
    private static final Instant ROUND_ONE_STOP = WHISTLE.plusSeconds(5).plus(Duration.ofMinutes(5));

    @Test
    void aNewGameHasItsHostPresentAndIsNotClosed() {
        GameSession game = lobbyGame(2);

        assertEquals(HostAbsence.none(), game.hostAbsence());
        assertEquals(Optional.empty(), game.closing());
        assertEquals(Optional.empty(), game.endReason());
    }

    @Test
    void theHostLeavingStartsTheirAbsenceAndChangesNothingElse() {
        GameSession lobby = lobbyGame(2);
        GameSession away = lobby.hostLeft(LEFT);

        assertEquals(HostAbsence.since(LEFT), away.hostAbsence());
        assertEquals(lobby.state(), away.state());
        assertEquals(lobby.rounds(), away.rounds());
    }

    @Test
    void leavingAgainKeepsTheFirstTimeTheHostLeft() {
        GameSession away = lobbyGame(2).hostLeft(LEFT);

        assertSame(away, away.hostLeft(LEFT.plusSeconds(30)));
    }

    @Test
    void theHostReturningEndsTheirAbsence() {
        GameSession back = lobbyGame(2).hostLeft(LEFT).hostReturned();

        assertEquals(HostAbsence.none(), back.hostAbsence());
        assertEquals(lobbyGame(2), back);
    }

    @Test
    void aFinishedGameNoLongerWaitsForItsHost() {
        GameSession finished = lobbyGame(1).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, WHISTLE.plusSeconds(30));

        assertSame(finished, finished.hostLeft(LEFT));
    }

    @Test
    void aClosedGameKeepsTheAbsenceItClosedForWhenTheHostReturns() {
        GameSession closed = lobbyGame(2).hostLeft(LEFT).closeForAbsentHost(CLOSE_DUE);

        assertSame(closed, closed.hostReturned());
    }

    @Test
    void theHostLeavingNeverChangesARunningRound() {
        GameSession running = lobbyGame(2).startRound(1, PLAYERS, WHISTLE);
        GameSession away = running.hostLeft(LEFT);

        assertEquals(running.rounds(), away.rounds());
        assertEquals(SessionState.IN_ROUND, away.state());
    }

    @Test
    void aLobbyIsDueToCloseOnlyOnceTheGraceAndSuspensionHavePassed() {
        GameSession away = lobbyGame(2).hostLeft(LEFT);

        assertFalse(away.isDueToCloseAt(CLOSE_DUE.minusNanos(1)));
        assertTrue(away.isDueToCloseAt(CLOSE_DUE));
    }

    @Test
    void aGameWithItsHostPresentIsNeverDueToClose() {
        assertFalse(lobbyGame(2).isDueToCloseAt(CLOSE_DUE.plusSeconds(3600)));
    }

    @Test
    void aRunningRoundKeepsTheGameOpenUntilItEnds() {
        GameSession running = lobbyGame(2).startRound(1, PLAYERS, WHISTLE).hostLeft(LEFT);
        Instant afterRoundOne = ROUND_ONE_STOP.plusSeconds(600);

        assertFalse(running.isDueToCloseAt(afterRoundOne));
        assertThrows(IllegalStateException.class, () -> running.closeForAbsentHost(afterRoundOne));

        GameSession between = running.endRound(1, RoundEndReason.TIME_UP, ROUND_ONE_STOP);
        assertTrue(between.isDueToCloseAt(afterRoundOne));
    }

    @Test
    void closingFinishesTheGameAsHostLeftAndKeepsItsRounds() {
        GameSession between = lobbyGame(3).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.TIME_UP, ROUND_ONE_STOP)
                .hostLeft(LEFT);
        Instant closing = CLOSE_DUE.plusSeconds(1);

        GameSession closed = between.closeForAbsentHost(closing);

        assertEquals(SessionState.FINISHED, closed.state());
        assertEquals(Optional.of(new GameClosing(closing, GameEndReason.HOST_LEFT)), closed.closing());
        assertEquals(Optional.of(closing), closed.endedAt());
        assertEquals(Optional.of(GameEndReason.HOST_LEFT), closed.endReason());
        assertEquals(between.rounds(), closed.rounds());
        assertEquals(between.hostAbsence(), closed.hostAbsence());
        assertEquals(Optional.empty(), closed.runningRound());
    }

    @Test
    void closingBeforeItIsDueIsRefused() {
        GameSession away = lobbyGame(2).hostLeft(LEFT);

        assertThrows(IllegalStateException.class, () -> away.closeForAbsentHost(CLOSE_DUE.minusNanos(1)));
        assertThrows(IllegalStateException.class, () -> lobbyGame(2).closeForAbsentHost(CLOSE_DUE));
    }

    @Test
    void aClosedGameCannotCloseAgainOrStartARound() {
        GameSession closed = lobbyGame(2).hostLeft(LEFT).closeForAbsentHost(CLOSE_DUE);

        assertFalse(closed.isDueToCloseAt(CLOSE_DUE.plusSeconds(60)));
        assertThrows(IllegalStateException.class, () -> closed.closeForAbsentHost(CLOSE_DUE.plusSeconds(60)));
        assertEquals(Optional.of(RoundControlRefusal.GAME_FINISHED), closed.refusalToStart(1, PLAYERS));
    }

    @Test
    void aGameThatPlaysItsLastRoundFinishesAsCompleted() {
        GameSession finished = lobbyGame(1).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.TIME_UP, ROUND_ONE_STOP);

        assertEquals(Optional.of(GameEndReason.COMPLETED), finished.endReason());
        assertEquals(Optional.empty(), finished.closing());
        assertEquals(Optional.of(ROUND_ONE_STOP), finished.endedAt());
    }

    @Test
    void aClosingTimeBelongsOnlyToAFinishedGame() {
        assertThrows(IllegalArgumentException.class,
                () -> game(SessionState.LOBBY, pendingRounds(2), HostAbsence.since(LEFT), Optional.of(CLOSE_DUE)));
    }

    @Test
    void aFinishedGameWithUnplayedRoundsMustHaveBeenClosed() {
        assertThrows(IllegalArgumentException.class,
                () -> game(SessionState.FINISHED, pendingRounds(2), HostAbsence.since(LEFT), Optional.empty()));
    }

    @Test
    void aGameThatPlayedEveryRoundWasNotClosedForItsHost() {
        GameSession finished = lobbyGame(1).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.TIME_UP, ROUND_ONE_STOP);

        assertThrows(IllegalArgumentException.class, () -> game(SessionState.FINISHED, finished.schedule(),
                HostAbsence.since(LEFT), Optional.of(CLOSE_DUE)));
    }

    @Test
    void aGameCannotCloseBeforeItWasLaunched() {
        assertThrows(IllegalArgumentException.class, () -> game(SessionState.FINISHED, pendingRounds(2),
                HostAbsence.since(LEFT), Optional.of(NOW.minusSeconds(1))));
    }

    @Test
    void refusesMissingAbsenceOrClosingTime() {
        assertThrows(IllegalArgumentException.class,
                () -> game(SessionState.LOBBY, pendingRounds(2), null, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new GameSession(1, HOST, OptionalLong.of(CONFIGURATION), CODE, SETTINGS, SessionState.LOBBY, NOW,
                        pendingRounds(2), HostAbsence.none(), null));
        assertThrows(IllegalArgumentException.class, () -> lobbyGame(2).hostLeft(null));
        assertThrows(IllegalArgumentException.class, () -> lobbyGame(2).isDueToCloseAt(null));
    }

    private static GameSession game(SessionState state, RoundSchedule<SessionRound> rounds, HostAbsence absence,
            Optional<Instant> closedAt) {
        return new GameSession(1, HOST, OptionalLong.of(CONFIGURATION), CODE, SETTINGS, state, NOW, rounds, absence,
                closedAt.map(at -> new GameClosing(at, GameEndReason.HOST_LEFT)));
    }
}
