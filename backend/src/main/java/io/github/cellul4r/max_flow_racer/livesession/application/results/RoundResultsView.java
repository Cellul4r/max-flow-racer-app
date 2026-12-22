package io.github.cellul4r.max_flow_racer.livesession.application.results;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * One ended round's results as the host or a player sees them (FR-046): the
 * ranked lines, the game's players for their nicknames and avatars, and, for
 * a player, their own ID so their line can be marked.
 */
public record RoundResultsView(GameSession game, SessionRound round, RoundResults results, List<Participant> players,
        Optional<Long> me) {

    public RoundResultsView {
        if (game == null || round == null || results == null || me == null || players == null
                || players.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Round results values must not be null");
        }
        players = List.copyOf(players);
    }
}
