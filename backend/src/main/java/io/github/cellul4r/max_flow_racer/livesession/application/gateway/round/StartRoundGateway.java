package io.github.cellul4r.max_flow_racer.livesession.application.gateway.round;

import java.time.Instant;

/** The host's start button: starts the countdown of one round of their game. */
public interface StartRoundGateway {

    /**
     * Starts the round in one step: locks the host's game, counts its active
     * players, asks {@code GameSession#refusalToStart}, and saves the started
     * round only when there is no refusal. Joins and removals in the same game
     * take turns with it, so none of them can slip in between the check and
     * the save.
     */
    RoundControlResult startRound(long sessionId, long hostId, int roundNumber, Instant now);
}
