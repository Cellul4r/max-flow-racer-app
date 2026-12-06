package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

/**
 * Finds one player's attempt in one round: each player has at most one
 * attempt per round. A record rather than two loose {@code long}s, so the
 * round and the player can never be passed the wrong way round.
 */
public record AttemptKey(long roundId, long participantId) {

    public AttemptKey {
        if (roundId <= 0 || participantId <= 0) {
            throw new IllegalArgumentException("Round and participant IDs must be positive");
        }
    }
}
