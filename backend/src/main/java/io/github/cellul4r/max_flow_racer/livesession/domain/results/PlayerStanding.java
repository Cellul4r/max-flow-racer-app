package io.github.cellul4r.max_flow_racer.livesession.domain.results;

/** One player's line in the game's standings: their points over the ended rounds and their rank (FR-082). */
public record PlayerStanding(long participantId, int totalPoints, int rank) {

    public PlayerStanding {
        if (participantId <= 0) {
            throw new IllegalArgumentException("Participant ID must be positive");
        }
        if (totalPoints < 0) {
            throw new IllegalArgumentException("Total points must not be negative");
        }
        if (rank < 1) {
            throw new IllegalArgumentException("Rank must be at least 1");
        }
    }
}
