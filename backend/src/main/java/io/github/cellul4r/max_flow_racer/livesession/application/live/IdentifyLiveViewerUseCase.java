package io.github.cellul4r.max_flow_racer.livesession.application.live;

import java.util.Optional;
import java.util.OptionalLong;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.player.PlayerInputs;

/**
 * Works out who opens a live connection (LS-6a). The host is named by the
 * temporary owner ID until HOST-AUTH, and comes first when both are sent; a
 * player by their seat cookie, which must belong to an active seat, so a
 * removed player cannot listen again. Anyone else is nobody.
 */
public final class IdentifyLiveViewerUseCase {
    private final PlayerSeatGateway seats;

    public IdentifyLiveViewerUseCase(PlayerSeatGateway seats) {
        if (seats == null) {
            throw new IllegalArgumentException("Live viewer dependencies must not be null");
        }
        this.seats = seats;
    }

    public Optional<LiveViewer> execute(Optional<String> seatToken, OptionalLong hostId) {
        if (seatToken == null || hostId == null) {
            throw new IllegalArgumentException("Seat token and host ID must not be null");
        }
        if (hostId.isPresent()) {
            return hostId.getAsLong() > 0
                    ? Optional.of(new LiveViewer.Host(hostId.getAsLong()))
                    : Optional.empty();
        }
        return PlayerInputs.seatDigest(seatToken)
                .flatMap(seats::findActiveSeat)
                .map(PlayerSeat::participant)
                .map(player -> new LiveViewer.Player(player.id(), player.sessionId()));
    }
}
