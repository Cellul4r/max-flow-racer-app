package io.github.cellul4r.max_flow_racer.livesession.application.results;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadScoreboardGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.ScoreboardSource;

/**
 * Tells the host that a round's board changed (FR-081, LS-6d), after a
 * player's verified finish. It reads the board the way a reload of the host's
 * page does, so both always agree. It never fails the finish: a read or send
 * that goes wrong is logged, and the host's page can read the board over HTTP.
 */
public final class ScoreboardAnnouncer {
    private static final Logger LOG = LoggerFactory.getLogger(ScoreboardAnnouncer.class);

    private final LoadScoreboardGateway scoreboards;
    private final LobbyPlayersGateway players;
    private final LiveUpdatesGateway live;

    public ScoreboardAnnouncer(LoadScoreboardGateway scoreboards, LobbyPlayersGateway players,
            LiveUpdatesGateway live) {
        if (scoreboards == null || players == null || live == null) {
            throw new IllegalArgumentException("Scoreboard announcement dependencies must not be null");
        }
        this.scoreboards = scoreboards;
        this.players = players;
        this.live = live;
    }

    public void announce(long sessionId, int roundNumber) {
        try {
            ScoreboardSource source = scoreboards.findScoreboard(sessionId, roundNumber)
                    .orElseThrow(GameSessionNotFoundException::new);
            ScoreboardView board = GetScoreboardUseCase.boardOf(source, players.findActiveBySession(sessionId),
                    roundNumber);
            live.scoreboardChanged(board.game(), board.scoreboard(), board.players());
        } catch (RuntimeException failed) {
            LOG.warn("The board of round {} of game {} was not announced", roundNumber, sessionId, failed);
        }
    }
}
