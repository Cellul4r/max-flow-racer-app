package io.github.cellul4r.max_flow_racer.livesession.application.results;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.cookie;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.closed;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.finished;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.SessionState;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerRoundResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerStanding;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * The game's standings and final results (FR-047, FR-082): each player's
 * points add up over the ended rounds, against in-memory games and attempts.
 */
class GetGameResultsUseCaseTest {
    private final ResultsGame race = new ResultsGame();
    private final GetGameResultsUseCase useCase = new GetGameResultsUseCase(race.endedRounds, race.participants,
            race.participants);

    @Test
    void theFinalResultsAddUpEveryRoundWithEachRoundsPoints() {
        // Round 1 (5 min): Ben 800 - 50 = 750, Ana 500, Cam never acted.
        race.play(1, RoundEndReason.TIME_UP, 300);
        race.endedRounds.attempts(1, finished(race.ben, 60, 1), finished(race.ana, 150, 0));
        // Round 2 (10 min): Cam 900, Ana 600, Ben still solving when the host ended it.
        race.play(2, RoundEndReason.HOST, 300);
        race.endedRounds.attempts(2, finished(race.cam, 60, 0), finished(race.ana, 240, 0),
                closed(race.ben, AttemptStatus.SOLVING, 0));

        GameResultsView view = useCase.forHost(HOST, race.game.id());

        assertEquals(SessionState.FINISHED, view.game().state());
        assertEquals(List.of(
                new PlayerStanding(race.ana.id(), 1100, 1),
                new PlayerStanding(race.cam.id(), 900, 2),
                new PlayerStanding(race.ben.id(), 750, 3)), view.standings().rows());
        assertEquals(List.of(1, 2), view.rounds().stream().map(RoundResults::roundNumber).toList());
        assertEquals(List.of(750, 500, 0), pointsOf(view.rounds().get(0)));
        assertEquals(List.of(900, 600, 0), pointsOf(view.rounds().get(1)));
        assertEquals(List.of(race.ana, race.ben, race.cam), view.players());
        assertEquals(Optional.empty(), view.me());
    }

    @Test
    void betweenRoundsTheStandingsCoverTheEndedRoundsOnly() {
        race.play(1, RoundEndReason.TIME_UP, 300);
        race.endedRounds.attempts(1, finished(race.cam, 60, 0));
        race.start(2);

        GameResultsView view = useCase.forPlayer(cookie(3));

        assertEquals(SessionState.IN_ROUND, view.game().state());
        assertEquals(List.of(1), view.rounds().stream().map(RoundResults::roundNumber).toList());
        assertEquals(List.of(
                new PlayerStanding(race.cam.id(), 800, 1),
                new PlayerStanding(race.ana.id(), 0, 2),
                new PlayerStanding(race.ben.id(), 0, 2)), view.standings().rows());
        assertEquals(Optional.of(race.cam.id()), view.me());
    }

    @Test
    void beforeAnyRoundHasEndedEveryoneHasZero() {
        GameResultsView view = useCase.forHost(HOST, race.game.id());

        assertEquals(List.of(), view.rounds());
        assertEquals(List.of(
                new PlayerStanding(race.ana.id(), 0, 1),
                new PlayerStanding(race.ben.id(), 0, 1),
                new PlayerStanding(race.cam.id(), 0, 1)), view.standings().rows());
    }

    @Test
    void anotherHostsOrAMissingGameLooksMissing() {
        assertThrows(GameSessionNotFoundException.class, () -> useCase.forHost(OTHER_HOST, race.game.id()));
        assertThrows(GameSessionNotFoundException.class, () -> useCase.forHost(HOST, 999));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forHost(HOST, 0));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forHost(0, race.game.id()));
    }

    @Test
    void aPlayerWithoutAnActiveSeatIsNotInTheGame() {
        assertThrows(SeatNotFoundException.class, () -> useCase.forPlayer(Optional.empty()));
        assertThrows(SeatNotFoundException.class, () -> useCase.forPlayer(cookie(9)));
    }

    private static List<Integer> pointsOf(RoundResults round) {
        return round.rows().stream().map(PlayerRoundResult::points).toList();
    }
}
