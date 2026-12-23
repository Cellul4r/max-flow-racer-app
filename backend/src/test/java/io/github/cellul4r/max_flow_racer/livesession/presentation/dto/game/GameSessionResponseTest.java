package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.game;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameconfiguration.domain.GameMode;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundState;
import io.github.cellul4r.max_flow_racer.livesession.presentation.dto.player.RoundProgressResponse;
import io.github.cellul4r.max_flow_racer.problem.domain.generation.settings.Difficulty;

class GameSessionResponseTest {

    private static final Instant GO = WHISTLE.plusSeconds(5);
    private static final Instant DEADLINE = GO.plusSeconds(5 * 60);

    @Test
    void copiesEveryFieldAndKeepsTheJoinCodeAsText() {
        var response = GameSessionResponse.from(session(9, OptionalLong.of(5)), SERVER_TIME);

        assertEquals(new GameSessionResponse(9, "012345", SessionState.LOBBY, 5L, "Friday race",
                "Two rounds before lunch", Difficulty.MEDIUM, GameMode.CHALLENGE, true, false, LAUNCHED,
                List.of(pending(1, 41, 5), pending(2, 42, 10)), null, null, LAUNCHED.plus(Duration.ofHours(8)),
                null, SERVER_TIME),
                response);
    }

    @Test
    void aDeletedSourceConfigurationBecomesNull() {
        assertNull(GameSessionResponse.from(session(9, OptionalLong.empty()), SERVER_TIME).sourceConfigurationId());
    }

    @Test
    void aStartedRoundShowsItsTimes() {
        var response = GameSessionResponse.from(startedSession(9), SERVER_TIME);

        assertEquals(SessionState.IN_ROUND, response.state());
        assertEquals(new SessionRoundResponse(1, 41, 5, RoundState.COUNTDOWN, WHISTLE, GO, DEADLINE, null, null),
                response.rounds().get(0));
        assertEquals(pending(2, 42, 10), response.rounds().get(1));
    }

    /** The stored state lags until the round is next saved; the answer shows the state at its own time. */
    @Test
    void eachRoundShowsItsStateAtTheServerTime() {
        GameSession started = startedSession(9);

        assertEquals(RoundState.COUNTDOWN, started.rounds().get(0).state());
        assertEquals(RoundState.COUNTDOWN, GameSessionResponse.from(started, GO.minusNanos(1000)).rounds().get(0).state());
        assertEquals(RoundState.ACTIVE, GameSessionResponse.from(started, GO).rounds().get(0).state());
        assertEquals(RoundState.ACTIVE, GameSessionResponse.from(started, DEADLINE).rounds().get(0).state());
    }

    @Test
    void anEndedRoundShowsWhenAndWhyItEnded() {
        Instant ended = GO.plusSeconds(60);
        GameSession game = startedSession(9).endRound(1, RoundEndReason.HOST, ended);

        assertEquals(new SessionRoundResponse(1, 41, 5, RoundState.ENDED, WHISTLE, GO, DEADLINE, ended,
                RoundEndReason.HOST), GameSessionResponse.from(game, ended.plusSeconds(1)).rounds().get(0));
    }

    /** LS-7f: the host sees their absence from its first second; players wait out the grace. */
    @Test
    void anAbsentHostSeesSinceWhenAndWhenTheGameCloses() {
        Instant left = SERVER_TIME.minusSeconds(1);

        var response = GameSessionResponse.from(startedSession(9).hostLeft(left), SERVER_TIME);

        assertEquals(left, response.hostAwaySince());
        assertEquals(left.plusSeconds(7 * 60), response.closesAt());
        assertNull(response.endReason());
    }

    @Test
    void aFinishedGameSaysWhyItEndedAndWaitsForNobody() {
        Instant closed = LAUNCHED.plusSeconds(7 * 60);
        GameSession abandoned = session(9, OptionalLong.of(5)).hostLeft(LAUNCHED).closeForAbsentHost(closed);
        GameSession played = startedSession(9).endRound(1, RoundEndReason.HOST, SERVER_TIME)
                .startRound(2, 1, SERVER_TIME).endRound(2, RoundEndReason.HOST, SERVER_TIME);

        var left = GameSessionResponse.from(abandoned, closed);
        assertEquals(GameEndReason.HOST_LEFT, left.endReason());
        assertNull(left.hostAwaySince());
        assertNull(left.closesAt());
        assertEquals(GameEndReason.COMPLETED, GameSessionResponse.from(played, SERVER_TIME).endReason());
        assertNull(left.openUntil());
    }

    /** LS-8d: the host's page warns shortly before; a running round is never cut short, so it has no limit. */
    @Test
    void anOpenGameSaysWhenItClosesIfNoRoundStarts() {
        Instant roundEnd = GO.plusSeconds(60);
        GameSession running = startedSession(9);

        assertNull(GameSessionResponse.from(running, SERVER_TIME).openUntil());
        assertEquals(roundEnd.plus(Duration.ofHours(8)), GameSessionResponse
                .from(running.endRound(1, RoundEndReason.HOST, roundEnd), SERVER_TIME).openUntil());
    }

    @Test
    void aPlayerSeesTheSameRoundWithoutItsProblem() {
        var round = startedSession(9).rounds().get(0);

        assertEquals(new RoundProgressResponse(1, 5, RoundState.ACTIVE, WHISTLE, GO, DEADLINE, null, null),
                RoundProgressResponse.from(round, GO));
        assertEquals(new RoundProgressResponse(2, 10, RoundState.PENDING, null, null, null, null, null),
                RoundProgressResponse.from(startedSession(9).rounds().get(1), GO));
    }

    private static SessionRoundResponse pending(int number, long problemId, int minutes) {
        return new SessionRoundResponse(number, problemId, minutes, RoundState.PENDING, null, null, null, null, null);
    }
}
