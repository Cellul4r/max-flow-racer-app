package io.github.cellul4r.max_flow_racer.livesession.application.live;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.player.PlayerInputs;

/**
 * Works out which player opens a live connection (LS-6a): the one whose seat
 * cookie it carries. The cookie must belong to an active seat, so a removed
 * player cannot listen again.
 */
public final class IdentifyLivePlayerUseCase {
    private final PlayerSeatGateway seats;

    public IdentifyLivePlayerUseCase(PlayerSeatGateway seats) {
        if (seats == null) {
            throw new IllegalArgumentException("Live player dependencies must not be null");
        }
        this.seats = seats;
    }

    public Optional<LiveViewer.Player> execute(Optional<String> seatToken) {
        if (seatToken == null) {
            throw new IllegalArgumentException("Seat token must not be null");
        }
        return PlayerInputs.seatDigest(seatToken)
                .flatMap(seats::findActiveSeat)
                .map(PlayerSeat::participant)
                .map(player -> new LiveViewer.Player(player.id(), player.sessionId()));
    }
}
