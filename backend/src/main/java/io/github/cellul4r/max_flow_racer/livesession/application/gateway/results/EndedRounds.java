package io.github.cellul4r.max_flow_racer.livesession.application.gateway.results;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.AttemptSummary;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * A game and the attempts of each of its ended rounds, by round number. A
 * player who never acted in a round has no attempt there.
 */
public record EndedRounds(GameSession game, Map<Integer, List<AttemptSummary>> attemptsByRound) {

    public EndedRounds {
        if (game == null || attemptsByRound == null || attemptsByRound.values().stream()
                .anyMatch(attempts -> attempts == null || attempts.stream().anyMatch(Objects::isNull))) {
            throw new IllegalArgumentException("Game and attempts must not be null");
        }
        Set<Integer> ended = game.rounds().stream()
                .filter(SessionRound::isEnded)
                .map(SessionRound::roundNumber)
                .collect(Collectors.toSet());
        if (!ended.equals(attemptsByRound.keySet())) {
            throw new IllegalArgumentException("Attempts must be given for exactly the ended rounds " + ended);
        }
        attemptsByRound = attemptsByRound.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> List.copyOf(entry.getValue())));
    }

    /**
     * Works out an ended round's results with the same rule that scored it
     * when it ended, so they match the points stored then.
     *
     * @param activePlayerIds the game's players in join order
     */
    public RoundResults resultsOf(SessionRound endedRound, List<Long> activePlayerIds) {
        List<AttemptSummary> attempts = attemptsByRound.get(endedRound.roundNumber());
        if (attempts == null) {
            throw new IllegalArgumentException("Round " + endedRound.roundNumber() + " has not ended");
        }
        return RoundResults.of(endedRound, game.settings().penaltiesEnabled(), activePlayerIds, attempts);
    }

    /** Every ended round's results, in round order. */
    public List<RoundResults> allResults(List<Long> activePlayerIds) {
        return game.rounds().stream()
                .filter(SessionRound::isEnded)
                .map(round -> resultsOf(round, activePlayerIds))
                .toList();
    }
}
