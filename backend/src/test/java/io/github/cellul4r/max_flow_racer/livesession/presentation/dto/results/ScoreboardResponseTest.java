package io.github.cellul4r.max_flow_racer.livesession.presentation.dto.results;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.WHISTLE;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.startedSession;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardView;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundScoreboard;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/** LS-6d: the live board's JSON reuses the results pages' rows and standings. */
class ScoreboardResponseTest {
    private static final Participant ALEX = new Participant(3, 9, new Nickname("Alex"), Avatar.STAR, WHISTLE);
    private static final Participant BO = new Participant(4, 9, new Nickname("Bo"), Avatar.CROSS, WHISTLE);

    @Test
    void aRunningRoundShowsItsFinisherAndWhoIsStillRacing() {
        GameSession game = startedSession(9);
        SessionRound round = game.rounds().getFirst();
        RoundResults board = RoundResults.running(round, false, List.of(3L, 4L), List.of(new AttemptSummary(4,
                AttemptStatus.VERIFIED_FINISHED, 0, Optional.of(WHISTLE.plusSeconds(65)))));
        var scoreboard = new RoundScoreboard(round, board, List.of(board),
                SessionStandings.of(List.of(3L, 4L), List.of(board)));

        ScoreboardResponse response = ScoreboardResponse.from(new ScoreboardView(game, scoreboard, List.of(ALEX, BO)));

        assertEquals(9, response.sessionId());
        assertEquals(1, response.roundNumber());
        assertEquals(List.of(4L, 3L), response.rows().stream().map(RoundResultRowResponse::playerId).toList());
        assertEquals(List.of(RoundResultStatus.FINISHED, RoundResultStatus.RACING),
                response.rows().stream().map(RoundResultRowResponse::status).toList());
        assertEquals(60_000L, response.rows().getFirst().timeTakenMillis());
        assertEquals(List.of("Bo", "Alex"), response.standings().stream().map(StandingResponse::nickname).toList());
        assertEquals(List.of(new RoundPointsResponse(1, 800)), response.standings().getFirst().rounds());
    }
}
