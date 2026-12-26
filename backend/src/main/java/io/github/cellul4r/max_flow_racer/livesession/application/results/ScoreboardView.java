package io.github.cellul4r.max_flow_racer.livesession.application.results;

import java.util.List;
import java.util.Objects;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundResults;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.RoundScoreboard;
import io.github.cellul4r.max_flow_racer.livesession.domain.results.SessionStandings;
import io.github.cellul4r.max_flow_racer.livesession.domain.round.SessionRound;

/**
 * A round's live board as the host sees it (FR-081, LS-6d): the board, and
 * the game's players for their nicknames and avatars.
 */
public record ScoreboardView(GameSession game, RoundScoreboard scoreboard, List<Participant> players) {

    public ScoreboardView {
        if (game == null || scoreboard == null || players == null || players.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Scoreboard values must not be null");
        }
        players = List.copyOf(players);
    }

    public SessionRound round() {
        return scoreboard.round();
    }

    /** The round's ranking so far. */
    public RoundResults board() {
        return scoreboard.board();
    }

    /** The game's totals with this round's points. */
    public SessionStandings totals() {
        return scoreboard.totals();
    }
}
