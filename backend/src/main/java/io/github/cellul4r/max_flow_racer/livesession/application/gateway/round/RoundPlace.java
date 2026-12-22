package io.github.cellul4r.max_flow_racer.livesession.application.gateway.round;

/**
 * Where a round is: its game and its number in that game. The deadline job
 * gets the rounds to close this way, and ending a round as ALL_FINISHED tells
 * which round it was, so it can be announced (LS-6c).
 */
public record RoundPlace(long sessionId, int roundNumber) {

    public RoundPlace {
        if (sessionId <= 0 || roundNumber <= 0) {
            throw new IllegalArgumentException("Session ID and round number must be positive");
        }
    }
}
