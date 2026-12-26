package io.github.cellul4r.max_flow_racer.livesession.application.round;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlaceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardAnnouncer;

/**
 * What follows a player's verified finish, which gameplay reports by the
 * round's database ID (FR-044, FR-081, LS-6d): the host hears the round's
 * new board first, then the round ends as ALL_FINISHED if that was the last
 * player still racing, which announces its end. A retried finish re-sends
 * the same board and finds the round already ended; both are harmless.
 */
public final class PlayerFinishedUseCase {
    private final RoundPlaceGateway places;
    private final ScoreboardAnnouncer scoreboard;
    private final EndRoundIfAllFinishedUseCase endRound;

    public PlayerFinishedUseCase(RoundPlaceGateway places, ScoreboardAnnouncer scoreboard,
            EndRoundIfAllFinishedUseCase endRound) {
        if (places == null || scoreboard == null || endRound == null) {
            throw new IllegalArgumentException("Player finished dependencies must not be null");
        }
        this.places = places;
        this.scoreboard = scoreboard;
        this.endRound = endRound;
    }

    public void execute(long roundId) {
        if (roundId <= 0) {
            throw new IllegalArgumentException("Round ID must be positive");
        }
        places.findPlace(roundId).ifPresent(round -> {
            scoreboard.announce(round.sessionId(), round.roundNumber());
            endRound.execute(roundId);
        });
    }
}
