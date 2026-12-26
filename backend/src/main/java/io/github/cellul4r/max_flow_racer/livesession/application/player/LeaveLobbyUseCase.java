package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.time.Clock;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.JoinLobbyGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/**
 * FR-113: a player leaves the lobby by themselves. Their place and nickname
 * are free at once, and their seat cookie stops working. Asking again, or
 * without a seat, is fine: there is nothing left to leave. Once the first
 * round has started they stay, so the results keep them and a player who
 * dropped out can come back (FR-103).
 */
public final class LeaveLobbyUseCase {
    private final JoinLobbyGateway lobbies;
    private final PlayerSeatGateway seats;
    private final Clock clock;
    private final LiveUpdatesGateway live;

    public LeaveLobbyUseCase(JoinLobbyGateway lobbies, PlayerSeatGateway seats, Clock clock, LiveUpdatesGateway live) {
        if (lobbies == null || seats == null || clock == null || live == null) {
            throw new IllegalArgumentException("Leave lobby dependencies must not be null");
        }
        this.lobbies = lobbies;
        this.seats = seats;
        this.clock = clock;
        this.live = live;
    }

    public void execute(Optional<String> seatToken) {
        Optional<Participant> player = seated(seatToken);
        if (player.isEmpty()) {
            return;
        }
        long sessionId = player.get().sessionId();
        long participantId = player.get().id();
        if (lobbies.leaveLobby(sessionId, participantId, clock.instant())) {
            live.playerLeft(sessionId, participantId);
        } else if (seated(seatToken).isPresent()) {
            // Still seated, so the game has started. Otherwise the host removed them a moment ago.
            throw NotInLobbyException.forLeaving();
        }
    }

    private Optional<Participant> seated(Optional<String> seatToken) {
        return PlayerInputs.seatDigest(seatToken).flatMap(seats::findActiveSeat).map(PlayerSeat::participant);
    }
}
