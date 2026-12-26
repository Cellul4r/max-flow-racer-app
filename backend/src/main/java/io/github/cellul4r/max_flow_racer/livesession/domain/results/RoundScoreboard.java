package io.github.cellul4r.max_flow_racer.livesession.domain.results;

import java.util.List;
import java.util.Objects;

import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * A round's live board (FR-081, LS-6d): the round, its ranking so far, every
 * round counted in the game's totals so far (the ended ones, and this one
 * while it runs) for each player's points per round, and the ranked totals.
 */
public record RoundScoreboard(SessionRound round, RoundResults board, List<RoundResults> rounds,
        SessionStandings totals) {

    public RoundScoreboard {
        if (round == null || board == null || totals == null || rounds == null
                || rounds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Scoreboard values must not be null");
        }
        if (board.roundNumber() != round.roundNumber() || !rounds.contains(board)) {
            throw new IllegalArgumentException("The board must be the round's, and counted in the totals");
        }
        rounds = List.copyOf(rounds);
    }
}
