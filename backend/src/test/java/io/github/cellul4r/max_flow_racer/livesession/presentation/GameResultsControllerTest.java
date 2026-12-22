package io.github.cellul4r.max_flow_racer.livesession.presentation;

import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.WHISTLE;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.session;
import static io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.startedSession;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotEndedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotStartedException;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GameResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetRoundResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetScoreboardUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.RoundResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardView;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Nickname;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundScoreboard;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;
import io.github.cellul4r.max_flow_racer.livesession.presentation.LiveSessionPresentationFixtures.ServerClock;
import io.github.cellul4r.max_flow_racer.shared.presentation.error.ApiExceptionHandler;
import jakarta.servlet.http.Cookie;

/**
 * Web layer only: the use cases are mocks, and the views they return are
 * built with the real domain rules. The game is the fixtures' two-round
 * Challenge game with penalties: round 1 opened at 10:00:03 and timed out at
 * 10:05:03; the host ended round 2, which opened at 10:10:05, at 10:12:05.
 */
@WebMvcTest(GameResultsController.class)
@Import({ ApiExceptionHandler.class, LiveSessionExceptionHandler.class, ServerClock.class })
class GameResultsControllerTest {
    private static final String OWNER_HEADER = "X-Owner-Id";
    private static final String SEAT = "abc";
    private static final Instant ROUND1_OPEN = WHISTLE.plusSeconds(5);
    private static final Instant ROUND2_OPEN = ROUND1_OPEN.plusSeconds(602);
    private static final Participant ALEX = new Participant(3, 9, new Nickname("Alex"), Avatar.STAR, WHISTLE);
    private static final Participant BO = new Participant(4, 9, new Nickname("Bo"), Avatar.CROSS, WHISTLE);
    private static final List<Participant> PLAYERS = List.of(ALEX, BO);
    private static final GameSession FINISHED = session(9, OptionalLong.of(5))
            .startRound(1, 2, WHISTLE)
            .endRound(1, RoundEndReason.TIME_UP, ROUND1_OPEN.plusSeconds(300))
            .startRound(2, 2, ROUND2_OPEN.minusSeconds(5))
            .endRound(2, RoundEndReason.HOST, ROUND2_OPEN.plusSeconds(120));
    /** Alex finished in 60 s with one wrong final answer: 800 - 50. Bo never acted. */
    private static final RoundResults ROUND1 = RoundResults.of(FINISHED.rounds().get(0), true, List.of(3L, 4L),
            List.of(new AttemptSummary(3, AttemptStatus.VERIFIED_FINISHED, 1, Optional.of(ROUND1_OPEN.plusSeconds(60)))));
    /** Bo finished 10-minute round 2 in 60 s: 900. Alex was still solving, with two wrong final answers. */
    private static final RoundResults ROUND2 = RoundResults.of(FINISHED.rounds().get(1), true, List.of(3L, 4L),
            List.of(new AttemptSummary(4, AttemptStatus.VERIFIED_FINISHED, 0, Optional.of(ROUND2_OPEN.plusSeconds(60))),
                    new AttemptSummary(3, AttemptStatus.SOLVING, 2, Optional.empty())));

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private GetRoundResultsUseCase roundResults;

    @MockitoBean
    private GetGameResultsUseCase gameResults;

    @MockitoBean
    private GetScoreboardUseCase scoreboards;

    @Test
    void theHostGetsARoundsResultsWithOnlyTheListedFields() throws Exception {
        when(roundResults.forHost(HOST, 9, 1)).thenReturn(roundView(Optional.empty()));

        mvc.perform(get("/api/sessions/9/rounds/1/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.*", hasSize(7)))
                .andExpect(jsonPath("$.sessionId").value(9))
                .andExpect(jsonPath("$.roundNumber").value(1))
                .andExpect(jsonPath("$.timeLimitMinutes").value(5))
                .andExpect(jsonPath("$.endReason").value("TIME_UP"))
                .andExpect(jsonPath("$.endedAt").value("2026-12-04T10:05:03Z"))
                .andExpect(jsonPath("$.myPlayerId").value(nullValue()))
                .andExpect(jsonPath("$.rows", hasSize(2)))
                .andExpect(jsonPath("$.rows[0].*", hasSize(8)))
                .andExpect(jsonPath("$.rows[0].rank").value(1))
                .andExpect(jsonPath("$.rows[0].playerId").value(3))
                .andExpect(jsonPath("$.rows[0].nickname").value("Alex"))
                .andExpect(jsonPath("$.rows[0].avatar").value("STAR"))
                .andExpect(jsonPath("$.rows[0].status").value("FINISHED"))
                .andExpect(jsonPath("$.rows[0].points").value(750))
                .andExpect(jsonPath("$.rows[0].timeTakenMillis").value(60_000))
                .andExpect(jsonPath("$.rows[0].wrongFinalAnswers").value(1))
                .andExpect(jsonPath("$.rows[1].playerId").value(4))
                .andExpect(jsonPath("$.rows[1].rank").value(2))
                .andExpect(jsonPath("$.rows[1].status").value("TIMEOUT"))
                .andExpect(jsonPath("$.rows[1].points").value(0))
                .andExpect(jsonPath("$.rows[1].timeTakenMillis").value(nullValue()))
                .andExpect(jsonPath("$.rows[1].wrongFinalAnswers").value(0));
    }

    @Test
    void aPlayerGetsTheSameResultsWithTheirOwnLineMarked() throws Exception {
        when(roundResults.forPlayer(Optional.of(SEAT), 1)).thenReturn(roundView(Optional.of(4L)));

        mvc.perform(get("/api/seats/me/rounds/1/results").cookie(new Cookie("mfr_seat", SEAT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myPlayerId").value(4))
                .andExpect(jsonPath("$.rows[0].nickname").value("Alex"));
    }

    @Test
    void anUnfinishedPlayerInARoundTheHostEndedShowsEndedByHost() throws Exception {
        when(roundResults.forHost(HOST, 9, 2)).thenReturn(new RoundResultsView(FINISHED, FINISHED.rounds().get(1),
                ROUND2, PLAYERS, Optional.empty()));

        mvc.perform(get("/api/sessions/9/rounds/2/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.endReason").value("HOST"))
                .andExpect(jsonPath("$.rows[0].nickname").value("Bo"))
                .andExpect(jsonPath("$.rows[0].points").value(900))
                .andExpect(jsonPath("$.rows[1].status").value("ENDED_BY_HOST"))
                .andExpect(jsonPath("$.rows[1].wrongFinalAnswers").value(2));
    }

    @Test
    void theHostGetsTheFinalResultsWithEachRoundsPointsAndTheTotal() throws Exception {
        when(gameResults.forHost(HOST, 9)).thenReturn(gameView(Optional.empty()));

        mvc.perform(get("/api/sessions/9/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.*", hasSize(6)))
                .andExpect(jsonPath("$.sessionId").value(9))
                .andExpect(jsonPath("$.title").value("Friday race"))
                .andExpect(jsonPath("$.state").value("FINISHED"))
                .andExpect(jsonPath("$.myPlayerId").value(nullValue()))
                .andExpect(jsonPath("$.endedRounds", hasSize(2)))
                .andExpect(jsonPath("$.endedRounds[1]").value(2))
                .andExpect(jsonPath("$.standings[0].*", hasSize(6)))
                .andExpect(jsonPath("$.standings[0].rank").value(1))
                .andExpect(jsonPath("$.standings[0].nickname").value("Bo"))
                .andExpect(jsonPath("$.standings[0].avatar").value("CROSS"))
                .andExpect(jsonPath("$.standings[0].totalPoints").value(900))
                .andExpect(jsonPath("$.standings[0].rounds[0].roundNumber").value(1))
                .andExpect(jsonPath("$.standings[0].rounds[0].points").value(0))
                .andExpect(jsonPath("$.standings[0].rounds[1].points").value(900))
                .andExpect(jsonPath("$.standings[1].nickname").value("Alex"))
                .andExpect(jsonPath("$.standings[1].rank").value(2))
                .andExpect(jsonPath("$.standings[1].totalPoints").value(750))
                .andExpect(jsonPath("$.standings[1].rounds[0].points").value(750))
                .andExpect(jsonPath("$.standings[1].rounds[1].points").value(0));
    }

    @Test
    void aPlayerGetsTheStandingsWithTheirOwnLineMarked() throws Exception {
        when(gameResults.forPlayer(Optional.of(SEAT))).thenReturn(gameView(Optional.of(3L)));

        mvc.perform(get("/api/seats/me/results").cookie(new Cookie("mfr_seat", SEAT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.myPlayerId").value(3));
    }

    @Test
    void beforeAnyRoundHasEndedEveryoneIsListedWithZero() throws Exception {
        GameSession lobby = session(9, OptionalLong.of(5));
        when(gameResults.forHost(HOST, 9)).thenReturn(new GameResultsView(lobby, PLAYERS, List.of(),
                SessionStandings.of(List.of(3L, 4L), List.of()), Optional.empty()));

        mvc.perform(get("/api/sessions/9/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.state").value("LOBBY"))
                .andExpect(jsonPath("$.endedRounds", hasSize(0)))
                .andExpect(jsonPath("$.standings", hasSize(2)))
                .andExpect(jsonPath("$.standings[1].rank").value(1))
                .andExpect(jsonPath("$.standings[1].rounds", hasSize(0)));
    }

    /** LS-6d: the host's live board, as a reloaded page reads it: finishers scored, the rest racing. */
    @Test
    void theHostGetsTheRunningRoundsBoardWithTheTotals() throws Exception {
        when(scoreboards.forHost(HOST, 9, 1)).thenReturn(liveBoard());

        mvc.perform(get("/api/sessions/9/rounds/1/scoreboard").header(OWNER_HEADER, HOST))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.*", hasSize(4)))
                .andExpect(jsonPath("$.sessionId").value(9))
                .andExpect(jsonPath("$.roundNumber").value(1))
                .andExpect(jsonPath("$.rows", hasSize(2)))
                .andExpect(jsonPath("$.rows[0].playerId").value(3))
                .andExpect(jsonPath("$.rows[0].status").value("FINISHED"))
                .andExpect(jsonPath("$.rows[0].points").value(800))
                .andExpect(jsonPath("$.rows[0].timeTakenMillis").value(60_000))
                .andExpect(jsonPath("$.rows[1].playerId").value(4))
                .andExpect(jsonPath("$.rows[1].status").value("RACING"))
                .andExpect(jsonPath("$.rows[1].points").value(0))
                .andExpect(jsonPath("$.rows[1].timeTakenMillis").value(nullValue()))
                .andExpect(jsonPath("$.standings[0].playerId").value(3))
                .andExpect(jsonPath("$.standings[0].totalPoints").value(800))
                .andExpect(jsonPath("$.standings[0].rounds[0].points").value(800))
                .andExpect(jsonPath("$.standings[1].totalPoints").value(0));
    }

    @Test
    void theBoardOfARoundNotStartedAnswers409AndAnotherHostsGame404() throws Exception {
        when(scoreboards.forHost(HOST, 9, 2)).thenThrow(new RoundNotStartedException());
        when(scoreboards.forHost(HOST, 8, 1)).thenThrow(new GameSessionNotFoundException());
        when(scoreboards.forHost(HOST, 9, 0)).thenThrow(
                new InvalidSessionRequestException("Round number must be positive"));

        mvc.perform(get("/api/sessions/9/rounds/2/scoreboard").header(OWNER_HEADER, HOST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This round hasn't started yet."));
        mvc.perform(get("/api/sessions/8/rounds/1/scoreboard").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/sessions/9/rounds/0/scoreboard").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/sessions/9/rounds/1/scoreboard"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aRoundThatHasNotEndedAnswers409() throws Exception {
        when(roundResults.forHost(HOST, 9, 2)).thenThrow(new RoundNotEndedException());

        mvc.perform(get("/api/sessions/9/rounds/2/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This round's results show once it has ended."));
    }

    @Test
    void anotherHostsGameOrAMissingRoundAnswers404() throws Exception {
        when(gameResults.forHost(HOST, 9)).thenThrow(new GameSessionNotFoundException());
        when(roundResults.forHost(HOST, 9, 3)).thenThrow(new RoundNotFoundException());

        mvc.perform(get("/api/sessions/9/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("We couldn't find that game session."));
        mvc.perform(get("/api/sessions/9/rounds/3/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("This game has no round with that number."));
    }

    @Test
    void aPlayerWithoutASeatAnswers401() throws Exception {
        when(gameResults.forPlayer(Optional.empty())).thenThrow(new SeatNotFoundException());
        when(roundResults.forPlayer(Optional.empty(), 1)).thenThrow(new SeatNotFoundException());

        mvc.perform(get("/api/seats/me/results"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("You're not in this game. Enter the game PIN to join."));
        mvc.perform(get("/api/seats/me/rounds/1/results"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidInputAnswers400() throws Exception {
        when(roundResults.forHost(HOST, 9, 0)).thenThrow(
                new InvalidSessionRequestException("Round number must be positive"));

        mvc.perform(get("/api/sessions/9/rounds/0/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/sessions/nine/results").header(OWNER_HEADER, HOST))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/sessions/9/results"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/seats/me/rounds/one/results"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void missingUseCasesAreRejected() {
        verifyNoInteractions(roundResults, gameResults, scoreboards);
        GetRoundResultsUseCase round = mock(GetRoundResultsUseCase.class);
        GetGameResultsUseCase game = mock(GetGameResultsUseCase.class);
        GetScoreboardUseCase board = mock(GetScoreboardUseCase.class);
        assertThrows(IllegalArgumentException.class, () -> new GameResultsController(null, game, board));
        assertThrows(IllegalArgumentException.class, () -> new GameResultsController(round, null, board));
        assertThrows(IllegalArgumentException.class, () -> new GameResultsController(round, game, null));
    }

    /** Round 1 of game 9 running: Alex finished 60 s after it opened (800), Bo still racing. */
    private static ScoreboardView liveBoard() {
        GameSession running = startedSession(9);
        SessionRound round = running.rounds().getFirst();
        RoundResults board = RoundResults.running(round, false, List.of(3L, 4L), List.of(new AttemptSummary(3,
                AttemptStatus.VERIFIED_FINISHED, 0, Optional.of(WHISTLE.plusSeconds(65)))));
        return new ScoreboardView(running, new RoundScoreboard(round, board, List.of(board),
                SessionStandings.of(List.of(3L, 4L), List.of(board))), PLAYERS);
    }

    private static RoundResultsView roundView(Optional<Long> me) {
        return new RoundResultsView(FINISHED, FINISHED.rounds().get(0), ROUND1, PLAYERS, me);
    }

    private static GameResultsView gameView(Optional<Long> me) {
        List<RoundResults> rounds = List.of(ROUND1, ROUND2);
        return new GameResultsView(FINISHED, PLAYERS, rounds, SessionStandings.of(List.of(3L, 4L), rounds), me);
    }
}
