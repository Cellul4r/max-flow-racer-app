package io.github.cellul4r.max_flow_racer.livesession.domain;

/** Makes the secret for a new player's seat cookie. */
public interface SeatTokenGenerator {

    SeatToken next();
}
