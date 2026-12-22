package io.github.cellul4r.max_flow_racer.gameplay.application.gateway;

import java.util.Optional;

/**
 * Who a seat cookie belongs to, and the rounds of their game, so a player
 * acts only on their own attempt (NFR-020, NFR-025). Live-session implements
 * it, so gameplay never depends on live-session.
 */
public interface PlayerRoundGateway {

    /**
     * The participant ID of the active seat with this token; empty for a
     * malformed, unknown, or removed seat, or one whose game ended too long ago.
     */
    Optional<Long> findActivePlayer(String seatToken);

    /** The ID of round {@code roundNumber} in the player's own game; empty when it has no such round. */
    Optional<Long> findRoundOfPlayer(long participantId, int roundNumber);
}
