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
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundControlRefusal;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * The two ways a game closes while its host is there (LS-8a): the host ends
 * it (FR-101), or no round starts for 8 hours (owner, 2026-12-23). Neither
 * cuts a running round short, and the rounds played are kept.
 */
class GameSessionClosingTest {

    private static final int PLAYERS = 3;
    private static final Duration LIMIT = Duration.ofHours(8);
    private static final Instant ROUND_ONE_END = WHISTLE.plusSeconds(90);
    private static final Instant LATER = ROUND_ONE_END.plusSeconds(60);

    @Test
    void aLobbyIsOpenForEightHoursFromItsLaunch() {
        GameSession lobby = lobbyGame(2);

        assertEquals(Optional.of(NOW.plus(LIMIT)), lobby.openUntil());
        assertFalse(lobby.isOpenTooLongAt(NOW.plus(LIMIT).minusNanos(1)));
        assertTrue(lobby.isOpenTooLongAt(NOW.plus(LIMIT)));
    }

    @Test
    void theEightHoursStartAgainWhenARoundEnds() {
        GameSession between = betweenRounds();

        assertEquals(Optional.of(ROUND_ONE_END.plus(LIMIT)), between.openUntil());
        assertFalse(between.isOpenTooLongAt(ROUND_ONE_END.plus(LIMIT).minusNanos(1)));
        assertTrue(between.isOpenTooLongAt(ROUND_ONE_END.plus(LIMIT)));
    }

    @Test
    void theLatestRoundCounts() {
        Instant roundTwoEnd = LATER.plusSeconds(120);
        GameSession game = lobbyGame(3).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, ROUND_ONE_END)
                .startRound(2, PLAYERS, LATER)
                .endRound(2, RoundEndReason.HOST, roundTwoEnd);

        assertEquals(Optional.of(roundTwoEnd.plus(LIMIT)), game.openUntil());
    }

    @Test
    void aRunningRoundHasNoLimitAndIsNeverCutShort() {
        GameSession running = lobbyGame(2).startRound(1, PLAYERS, WHISTLE);
        Instant muchLater = NOW.plus(LIMIT).plus(LIMIT);

        assertEquals(Optional.empty(), running.openUntil());
        assertFalse(running.isOpenTooLongAt(muchLater));
        assertThrows(IllegalStateException.class, () -> running.closeAfterTooLong(muchLater));
        assertThrows(IllegalStateException.class, () -> running.closeByHost(muchLater));
    }

    @Test
    void closingAfterTooLongFinishesTheGameAndKeepsItsRounds() {
        Instant closing = ROUND_ONE_END.plus(LIMIT).plusSeconds(1);
        GameSession between = betweenRounds();

        assertClosed(between, between.closeAfterTooLong(closing), closing, GameEndReason.OPEN_TOO_LONG);
    }

    @Test
    void closingBeforeTheEightHoursAreOverIsRefused() {
        assertThrows(IllegalStateException.class,
                () -> lobbyGame(2).closeAfterTooLong(NOW.plus(LIMIT).minusNanos(1)));
    }

    @Test
    void theHostEndsTheirGameAtAnyTimeWithoutARunningRound() {
        GameSession lobby = lobbyGame(2);
        GameSession between = betweenRounds();

        assertClosed(lobby, lobby.closeByHost(LATER), LATER, GameEndReason.ENDED_BY_HOST);
        assertClosed(between, between.closeByHost(LATER), LATER, GameEndReason.ENDED_BY_HOST);
    }

    @Test
    void aFinishedGameHasNoLimitAndCannotBeClosed() {
        GameSession completed = lobbyGame(1).startRound(1, PLAYERS, WHISTLE)
                .endRound(1, RoundEndReason.HOST, ROUND_ONE_END);
        GameSession closed = lobbyGame(2).closeByHost(LATER);
        Instant muchLater = LATER.plus(LIMIT).plus(LIMIT);

        for (GameSession finished : List.of(completed, closed)) {
            assertEquals(Optional.empty(), finished.openUntil());
            assertFalse(finished.isOpenTooLongAt(muchLater));
            assertThrows(IllegalStateException.class, () -> finished.closeAfterTooLong(muchLater));
            assertThrows(IllegalStateException.class, () -> finished.closeByHost(muchLater));
        }
        assertEquals(Optional.of(GameEndReason.COMPLETED), completed.endReason());
    }

    @ParameterizedTest
    @EnumSource(names = "COMPLETED", mode = EnumSource.Mode.EXCLUDE)
    void aClosedGameTellsWhenAndWhyItClosed(GameEndReason reason) {
        GameSession closed = new GameSession(1, HOST, OptionalLong.of(CONFIGURATION), CODE, SETTINGS,
                SessionState.FINISHED, NOW, pendingRounds(2), HostAbsence.since(NOW),
                Optional.of(new GameClosing(LATER, reason)));

        assertEquals(Optional.of(reason), closed.endReason());
        assertEquals(Optional.of(LATER), closed.endedAt());
    }

    @Test
    void aClosingNeedsATimeAndAReasonOtherThanCompleted() {
        assertThrows(IllegalArgumentException.class, () -> new GameClosing(null, GameEndReason.HOST_LEFT));
        assertThrows(IllegalArgumentException.class, () -> new GameClosing(LATER, null));
        assertThrows(IllegalArgumentException.class, () -> new GameClosing(LATER, GameEndReason.COMPLETED));
    }

    @Test
    void theLimitIsReadAtATime() {
        assertThrows(IllegalArgumentException.class, () -> lobbyGame(2).isOpenTooLongAt(null));
        assertThrows(IllegalArgumentException.class, () -> lobbyGame(2).closeByHost(null));
    }

    private static GameSession betweenRounds() {
        return lobbyGame(2).startRound(1, PLAYERS, WHISTLE).endRound(1, RoundEndReason.HOST, ROUND_ONE_END);
    }

    private static void assertClosed(GameSession before, GameSession closed, Instant at, GameEndReason reason) {
        assertEquals(SessionState.FINISHED, closed.state());
        assertEquals(Optional.of(new GameClosing(at, reason)), closed.closing());
        assertEquals(Optional.of(at), closed.endedAt());
        assertEquals(Optional.of(reason), closed.endReason());
        assertEquals(before.rounds(), closed.rounds());
        assertEquals(before.hostAbsence(), closed.hostAbsence());
        assertEquals(Optional.of(RoundControlRefusal.GAME_FINISHED), closed.refusalToStart(1, PLAYERS));
    }
}
