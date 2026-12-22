package io.github.cellul4r.max_flow_racer.livesession.application.results;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;

/**
 * The game's standings over its ended rounds, which are the final results
 * once it has FINISHED (FR-047, FR-082): each ended round's results, in round
 * order, for the per-round points, and the totals ranked. For a player, their
 * own ID marks their line.
 */
public record GameResultsView(GameSession game, List<Participant> players, List<RoundResults> rounds,
        SessionStandings standings, Optional<Long> me) {

    public GameResultsView {
        if (game == null || standings == null || me == null || players == null || rounds == null
                || players.stream().anyMatch(Objects::isNull) || rounds.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Game results values must not be null");
        }
        players = List.copyOf(players);
        rounds = List.copyOf(rounds);
    }
}
