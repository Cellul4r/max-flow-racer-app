package io.github.cellul4r.max_flow_racer.livesession.application.round;

import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.EndedRounds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.results.LoadEndedRoundsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GameResultsView;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetGameResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.GetRoundResultsUseCase;
import io.github.cellul4r.max_flow_racer.livesession.application.results.ResultsReaders;
import io.github.cellul4r.max_flow_racer.livesession.application.results.RoundResultsView;
import io.github.cellul4r.max_flow_racer.livesession.domain.game.GameEndReason;

/**
 * Tells everyone that a round ended (LS-6c), the one way for all three ends:
 * the host's button, the deadline job, and everyone finishing. It reads the
 * round's results the way the results pages do, so the announcement and a
 * later page read always agree, and after the last round it also announces
 * the game's final results. A game closed right after the round, for its
 * absent host or by its host, is not announced here:
 * {@code GameClosedAnnouncer} does that (LS-7d, LS-8d). It runs after the end
 * was committed, and never fails it: a read or send that goes wrong is
 * logged, and browsers can read the results over HTTP.
 */
public final class RoundEndAnnouncer {
    private static final Logger LOG = LoggerFactory.getLogger(RoundEndAnnouncer.class);

    private final LoadEndedRoundsGateway endedRounds;
    private final LobbyPlayersGateway players;
    private final LiveUpdatesGateway live;

    public RoundEndAnnouncer(LoadEndedRoundsGateway endedRounds, LobbyPlayersGateway players,
            LiveUpdatesGateway live) {
        if (endedRounds == null || players == null || live == null) {
            throw new IllegalArgumentException("Round end announcement dependencies must not be null");
        }
        this.endedRounds = endedRounds;
        this.players = players;
        this.live = live;
    }

    public void announce(long sessionId, int roundNumber) {
        try {
            EndedRounds filed = endedRounds.findEndedRounds(sessionId).orElseThrow(GameSessionNotFoundException::new);
            var reading = new ResultsReaders.Reading(filed, players.findActiveBySession(sessionId), Optional.empty());
            RoundResultsView round = GetRoundResultsUseCase.resultsOf(reading, roundNumber);
            live.roundEnded(round.game(), round.round(), round.results(), round.players());
            if (filed.game().endReason().equals(Optional.of(GameEndReason.COMPLETED))) {
                GameResultsView game = GetGameResultsUseCase.standingsOf(reading);
                live.gameFinished(game.game(), game.rounds(), game.standings(), game.players());
            }
        } catch (RuntimeException failed) {
            LOG.warn("The end of round {} of game {} was not announced", roundNumber, sessionId, failed);
        }
    }
}
