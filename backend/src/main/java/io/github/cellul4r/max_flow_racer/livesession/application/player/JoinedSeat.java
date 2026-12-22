package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatToken;

/**
 * The seat a join ended with. A new seat comes with its new seat token for
 * the cookie; a browser that already had a seat in this game gets that seat
 * back with no new token.
 */
public record JoinedSeat(Participant participant, Optional<SeatToken> newToken) {

    public JoinedSeat {
        if (participant == null || newToken == null) {
            throw new IllegalArgumentException("Joined seat values must not be null");
        }
    }

    /** Whether this join created the seat (true) or returned the browser's existing seat (false). */
    public boolean created() {
        return newToken.isPresent();
    }
}
