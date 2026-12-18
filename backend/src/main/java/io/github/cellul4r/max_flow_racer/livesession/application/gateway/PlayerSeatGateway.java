package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.Avatar;
import io.github.cellul4r.max_flow_racer.livesession.domain.SeatTokenDigest;

/** The wristband scanner: finds a player's own seat from their seat cookie. */
public interface PlayerSeatGateway {

    /** The active seat with this digest, with its game's title and state; empty for unknown or removed seats. */
    Optional<PlayerSeat> findActiveSeat(SeatTokenDigest digest);

    /** Changes the avatar of an active seat. */
    void changeAvatar(long participantId, Avatar avatar);
}
