package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

/**
 * Whether wrong final answers cost points in a round (FR-013, FR-078), so the
 * player can be told. It is a setting of the game, so the live-session module
 * implements this port; gameplay only passes it on and never scores.
 */
public interface RoundPenaltiesGateway {

    /** True when the round's game has penalties on; false for a round that does not exist. */
    boolean hasPenalties(long roundId);
}
