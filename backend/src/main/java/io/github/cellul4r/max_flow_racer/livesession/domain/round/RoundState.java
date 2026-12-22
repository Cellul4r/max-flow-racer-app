package io.github.cellul4r.max_flow_racer.livesession.domain.round;

/** Where a session round is: PENDING -> COUNTDOWN -> ACTIVE -> ENDED. */
public enum RoundState {
    PENDING,
    COUNTDOWN,
    ACTIVE,
    ENDED
}
