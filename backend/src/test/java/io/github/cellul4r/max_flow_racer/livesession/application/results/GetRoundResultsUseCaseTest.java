package io.github.cellul4r.max_flow_racer.livesession.application.results;

import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LiveSessionUseCaseFixtures.OTHER_HOST;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.LobbyUseCaseFixtures.cookie;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.GO;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.closed;
import static io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame.finished;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import io.github.cellul4r.max_flow_racer.gameplay.domain.attempt.AttemptStatus;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.game.InvalidSessionRequestException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotEndedException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.round.RoundNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.PlayerRoundResult;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/**
 * One ended round's results for the host or a player (FR-046), against
 * in-memory games and attempts.
 */
class GetRoundResultsUseCaseTest {
    private final ResultsGame race = new ResultsGame();
    private final GetRoundResultsUseCase useCase = new GetRoundResultsUseCase(race.endedRounds,
            race.participants, race.participants);

    @Test
    void theHostSeesEveryPlayerRankedWithTheirWrongAnswersIncludingOneWhoNeverActed() {
        race.play(1, RoundEndReason.TIME_UP, 300);
        // Ben: 60 s of 300 s with one wrong final answer is 800 - 50; Cam ran out of time; Ana never acted.
        race.endedRounds.attempts(1,
                finished(race.ben, 60, 1),
                closed(race.cam, AttemptStatus.TIMEOUT, 2));

        RoundResultsView view = useCase.forHost(HOST, race.game.id(), 1);

        assertEquals(List.of(
                new PlayerRoundResult(race.ben.id(), AttemptStatus.VERIFIED_FINISHED, 750,
                        Optional.of(GO.plusSeconds(60)), 1, 1),
                new PlayerRoundResult(race.ana.id(), AttemptStatus.TIMEOUT, 0, Optional.empty(), 0, 2),
                new PlayerRoundResult(race.cam.id(), AttemptStatus.TIMEOUT, 0, Optional.empty(), 2, 2)),
                view.results().rows());
        assertEquals(List.of(race.ana, race.ben, race.cam), view.players());
        assertEquals(race.current().rounds().get(0), view.round());
        assertEquals(Optional.empty(), view.me());
    }

    @Test
    void aPlayerSeesTheSameResultsWithTheirOwnLineMarked() {
        race.play(1, RoundEndReason.HOST, 100);
        race.endedRounds.attempts(1, finished(race.cam, 30, 0));

        RoundResultsView view = useCase.forPlayer(cookie(2), 1);

        assertEquals(Optional.of(race.ben.id()), view.me());
        assertEquals(useCase.forHost(HOST, race.game.id(), 1).results(), view.results());
        assertEquals(List.of(AttemptStatus.VERIFIED_FINISHED, AttemptStatus.ENDED_BY_HOST,
                AttemptStatus.ENDED_BY_HOST), view.results().rows().stream().map(PlayerRoundResult::status).toList());
    }

    @Test
    void aRoundThatHasNotEndedHasNoResultsYet() {
        race.play(1, RoundEndReason.HOST, 100);
        race.start(2);

        var running = assertThrows(RoundNotEndedException.class, () -> useCase.forHost(HOST, race.game.id(), 2));
        assertEquals("This round's results show once it has ended.", running.getMessage());
        assertThrows(RoundNotEndedException.class, () -> useCase.forPlayer(cookie(1), 2));
    }

    @Test
    void aRoundThatHasNotStartedHasNoResultsYet() {
        assertThrows(RoundNotEndedException.class, () -> useCase.forHost(HOST, race.game.id(), 1));
    }

    @Test
    void aRoundNumberTheGameLacksIsNotFound() {
        var missing = assertThrows(RoundNotFoundException.class, () -> useCase.forHost(HOST, race.game.id(), 3));

        assertEquals("This game has no round with that number.", missing.getMessage());
        assertThrows(RoundNotFoundException.class, () -> useCase.forPlayer(cookie(1), 3));
    }

    @Test
    void anotherHostsOrAMissingGameLooksMissing() {
        race.play(1, RoundEndReason.HOST, 100);

        assertThrows(GameSessionNotFoundException.class, () -> useCase.forHost(OTHER_HOST, race.game.id(), 1));
        assertThrows(GameSessionNotFoundException.class, () -> useCase.forHost(HOST, 999, 1));
    }

    @Test
    void aPlayerWithoutAnActiveSeatIsNotInTheGame() {
        race.play(1, RoundEndReason.HOST, 100);

        assertThrows(SeatNotFoundException.class, () -> useCase.forPlayer(Optional.empty(), 1));
        assertThrows(SeatNotFoundException.class, () -> useCase.forPlayer(Optional.of("garbage"), 1));
        assertThrows(SeatNotFoundException.class, () -> useCase.forPlayer(cookie(9), 1));
    }

    @ParameterizedTest
    @ValueSource(ints = { 0, -1 })
    void aRoundNumberBelowOneIsRejected(int roundNumber) {
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forHost(HOST, race.game.id(), roundNumber));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forPlayer(cookie(1), roundNumber));
    }

    @Test
    void nonPositiveIdsAreRejected() {
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forHost(0, race.game.id(), 1));
        assertThrows(InvalidSessionRequestException.class, () -> useCase.forHost(HOST, 0, 1));
    }

    @Test
    void missingDependenciesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new GetRoundResultsUseCase(null, race.participants, race.participants));
        assertThrows(IllegalArgumentException.class,
                () -> new GetRoundResultsUseCase(race.endedRounds, null, race.participants));
        assertThrows(IllegalArgumentException.class,
                () -> new GetRoundResultsUseCase(race.endedRounds, race.participants, null));
    }
}
