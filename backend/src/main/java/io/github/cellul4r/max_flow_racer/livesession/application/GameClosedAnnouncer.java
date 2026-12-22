package io.github.cellul4r.max_flow_racer.livesession.application;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.cellul4r.max_flow_racer.livesession.application.error.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LobbyPlayersGateway;

/**
 * Tells everyone that a game closed because its host never came back
 * (LS-7d), with the standings of the rounds played (FR-108). Like
 * {@link RoundEndAnnouncer}, it reads them the way the results pages do, runs
 * after the closing was committed, and never fails it.
 */
public final class GameClosedAnnouncer {
    private static final Logger LOG = LoggerFactory.getLogger(GameClosedAnnouncer.class);

    private final LoadEndedRoundsGateway endedRounds;
    private final LobbyPlayersGateway players;
    private final LiveUpdatesGateway live;

    public GameClosedAnnouncer(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players,
            LiveUpdatesGateway live) {
        if (endedRounds == null || players == null || live == null) {
            throw new IllegalArgumentException("Game closed announcement dependencies must not be null");
        }
        this.endedRounds = endedRounds;
        this.players = players;
        this.live = live;
    }

    public void announce(long sessionId) {
        try {
            EndedRounds filed = endedRounds.findEndedRounds(sessionId).orElseThrow(GameSessionNotFoundException::new);
            GameResultsView results = GetGameResultsUseCase.standingsOf(
                    new ResultsReaders.Reading(filed, players.findActiveBySession(sessionId), Optional.empty()));
            live.gameClosed(results.game(), results.rounds(), results.standings(), results.players());
        } catch (RuntimeException failed) {
            LOG.warn("The closing of game {} was not announced", sessionId, failed);
        }
    }
}
