package io.github.cellul4r.max_flow_racer.livesession.application.gateway.round;

import java.time.Instant;

/** The host's "Start now": the round starts without waiting for the rest of its countdown. */
public interface SkipCountdownGateway {

    /**
     * Skips the countdown in one step: locks the host's game, asks
     * {@code GameSession#refusalToSkipCountdown}, and saves the round's new
     * times only when there is no refusal. The end of a round locks the same
     * game, so they take turns. A countdown that is already over changes
     * nothing.
     */
    RoundControlResult skipCountdown(long sessionId, long hostId, int roundNumber, Instant now);
}
