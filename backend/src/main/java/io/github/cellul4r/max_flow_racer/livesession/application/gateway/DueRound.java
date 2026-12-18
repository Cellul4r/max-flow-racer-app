package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

/** A round the deadline job should close: its game and its number in that game. */
public record DueRound(long sessionId, int roundNumber) {

    public DueRound {
        if (sessionId <= 0 || roundNumber <= 0) {
            throw new IllegalArgumentException("Session ID and round number must be positive");
        }
    }
}
