package io.github.cellul4r.max_flow_racer.livesession.application.results;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.GO;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.finished;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotStartedException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerRoundResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerStanding;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * LS-6d: the host's live board for a round (FR-081): this round's ranking so
 * far and the game's totals with it, read again after a page reload.
 */
class GetScoreboardUseCaseTest {
    private final ResultsGame race = new ResultsGame();
    private final GetScoreboardUseCase useCase = new GetScoreboardUseCase(race.endedRounds, race.participants);

    @Test
    void aRunningRoundShowsItsFinishersScoredAndTheRestRacing() {
        race.start(1);
        race.endedRounds.attempts(1, finished(race.ben, 60, 0), solving(race.cam));

        ScoreboardView board = useCase.forHost(HOST, race.game.id(), 1);

        assertEquals(race.current().rounds().getFirst(), board.round());
        assertEquals(List.of(
                new PlayerRoundResult(race.ben.id(), AttemptStatus.VERIFIED_FINISHED, 800,
                        Optional.of(GO.plusSeconds(60)), 0, 1),
                racing(race.ana.id(), 2),
                racing(race.cam.id(), 2)), board.board().rows());
        assertEquals(List.of(race.ana, race.ben, race.cam), board.players());
    }

    @Test
    void theTotalsAddTheRunningRoundToTheEndedOnes() {
        race.play(1, RoundEndReason.HOST, 120);
        race.endedRounds.attempts(1, finished(race.ana, 60, 0));
        race.start(2);
        race.endedRounds.attempts(2, finished(race.ben, 60, 0));

        ScoreboardView board = useCase.forHost(HOST, race.game.id(), 2);

        assertEquals(List.of(
                new PlayerStanding(race.ben.id(), 900, 1),
                new PlayerStanding(race.ana.id(), 800, 2),
                new PlayerStanding(race.cam.id(), 0, 3)), board.totals().rows());
    }

    @Test
    void anEndedRoundsBoardIsItsResults() {
        race.play(1, RoundEndReason.TIME_UP, 300);
        race.endedRounds.attempts(1, finished(race.cam, 30, 0));
        GetRoundResultsUseCase results = new GetRoundResultsUseCase(race.endedRounds, race.participants,
                race.participants);

        ScoreboardView board = useCase.forHost(HOST, race.game.id(), 1);

        assertEquals(results.forHost(HOST, race.game.id(), 1).results(), board.board());
    }

    @Test
    void aRoundThatHasNotStartedHasNoBoardYet() {
        RoundNotStartedException error = assertThrows(RoundNotStartedException.class,
                () -> useCase.forHost(HOST, race.game.id(), 1));

        assertEquals("This round hasn't started yet.", error.getMessage());
    }

    @Test
    void anotherHostsGameAMissingGameOrAMissingRoundIsNotFound() {
        race.start(1);

        assertThrows(GameSessionNotFoundException.class, () -> useCase.forHost(OTHER_HOST, race.game.id(), 1));
        assertThrows(GameSessionNotFoundException.class, () -> useCase.forHost(HOST, race.game.id() + 9, 1));
        assertThrows(RoundNotFoundException.class, () -> useCase.forHost(HOST, race.game.id(), 3));
    }

    @Test
    void rejectsInvalidInputAndMissingDependencies() {
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forHost(0, race.game.id(), 1));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forHost(HOST, 0, 1));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forHost(HOST, race.game.id(), 0));
        assertThrows(IllegalArgumentException.class, () -> new GetScoreboardUseCase(null, race.participants));
        assertThrows(IllegalArgumentException.class, () -> new GetScoreboardUseCase(race.endedRounds, null));
    }

    private static AttemptSummary solving(Participant player) {
        return new AttemptSummary(player.id(), AttemptStatus.SOLVING, 0, Optional.empty());
    }

    private static PlayerRoundResult racing(long playerId, int rank) {
        return new PlayerRoundResult(playerId, AttemptStatus.SOLVING, 0, Optional.empty(), 0, rank);
    }
}
