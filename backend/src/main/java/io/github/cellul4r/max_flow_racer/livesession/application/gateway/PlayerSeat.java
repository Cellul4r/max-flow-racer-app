package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

import io.github.cellul4r.max_flow_racer.livesession.domain.Participant;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;

/** A player's own seat, with what the player needs to know about the game it is in. */
public record PlayerSeat(Participant participant, String sessionTitle, SessionState sessionState) {

    public PlayerSeat {
        if (participant == null || sessionTitle == null || sessionState == null) {
            throw new IllegalArgumentException("Player seat values must not be null");
        }
    }
}
