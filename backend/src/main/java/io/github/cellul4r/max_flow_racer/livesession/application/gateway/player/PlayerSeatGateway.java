package io.github.cellul4r.max_flow_racer.livesession.application.gateway.player;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.SeatTokenDigest;

/** The wristband scanner: finds a player's own seat from their seat cookie. */
public interface PlayerSeatGateway {

    /**
     * The active seat with this digest, with its game's title and state;
     * empty for an unknown or removed seat, or one whose game ended an hour
     * ago or more ({@code SeatLifetime}).
     */
    Optional<PlayerSeat> findActiveSeat(SeatTokenDigest digest);

    /** Changes the avatar of an active seat. */
    void changeAvatar(long participantId, Avatar avatar);
}
