package io.github.cellul4r.max_flow_racer.livesession.application.round;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.round.RoundPlaceGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.results.ScoreboardAnnouncer;

/**
 * What follows a player's wrong final answer, which gameplay reports by the
 * round's database ID: the host hears the round's board again, whose line for
 * that player now counts the answer (FR-081, FR-083, WEB-11a). Nothing else
 * changes, because the player goes on solving.
 */
public final class AnnounceWrongAnswerUseCase {
    private final RoundPlaceGateway places;
    private final ScoreboardAnnouncer scoreboard;

    public AnnounceWrongAnswerUseCase(RoundPlaceGateway places, ScoreboardAnnouncer scoreboard) {
        if (places == null || scoreboard == null) {
            throw new IllegalArgumentException("Wrong answer dependencies must not be null");
        }
        this.places = places;
        this.scoreboard = scoreboard;
    }

    public void execute(long roundId) {
        if (roundId <= 0) {
            throw new IllegalArgumentException("Round ID must be positive");
        }
        places.findPlace(roundId).ifPresent(round -> scoreboard.announce(round.sessionId(), round.roundNumber()));
    }
}
