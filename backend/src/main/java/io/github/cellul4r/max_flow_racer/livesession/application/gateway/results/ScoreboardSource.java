package io.github.cellul4r.max_flow_racer.livesession.application.gateway.results;

import java.util.List;
import java.util.Objects;

import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;

/**
 * What a round's live board is worked out from (LS-6d): the game with its
 * ended rounds, for the totals so far, and the attempts of the round asked
 * for, none when it has not started.
 */
public record ScoreboardSource(EndedRounds filed, List<AttemptSummary> roundAttempts) {

    public ScoreboardSource {
        if (filed == null || roundAttempts == null || roundAttempts.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Scoreboard values must not be null");
        }
        roundAttempts = List.copyOf(roundAttempts);
    }
}
