package io.github.cellul4r.max_flow_racer.livesession.application.results;

import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.support.ResultsGame;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.RoundEndReason;

/** The results views refuse missing values. */
class ResultsViewsTest {
    private final ResultsGame race = new ResultsGame();

    @Test
    void aRoundsResultsViewNeedsEveryValue() {
        race.play(1, RoundEndReason.HOST, 10);
        var game = race.current();
        var round = game.rounds().get(0);
        var results = RoundResults.of(round, true, List.of(), List.of());

        assertThrows(IllegalArgumentException.class,
                () -> new RoundResultsView(null, round, results, List.of(), Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundResultsView(game, null, results, List.of(), Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundResultsView(game, round, null, List.of(), Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundResultsView(game, round, results, null, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new RoundResultsView(game, round, results, List.of(), null));
    }

    @Test
    void theGamesResultsViewNeedsEveryValue() {
        var game = race.current();
        var standings = SessionStandings.of(List.of(), List.of());

        assertThrows(IllegalArgumentException.class,
                () -> new GameResultsView(null, List.of(), List.of(), standings, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new GameResultsView(game, null, List.of(), standings, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new GameResultsView(game, List.of(), null, standings, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new GameResultsView(game, List.of(), List.of(), null, Optional.empty()));
        assertThrows(IllegalArgumentException.class,
                () -> new GameResultsView(game, List.of(), List.of(), standings, null));
    }
}
