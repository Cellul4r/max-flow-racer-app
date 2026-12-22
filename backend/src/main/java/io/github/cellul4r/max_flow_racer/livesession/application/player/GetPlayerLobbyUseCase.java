package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.application.error.player.SeatNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeatGateway;

/** A player's lobby view, found from their seat cookie: their own seat and everyone in the game. */
public final class GetPlayerLobbyUseCase {
    private final PlayerSeatGateway seats;
    private final LobbyPlayersGateway players;

    public GetPlayerLobbyUseCase(PlayerSeatGateway seats, LobbyPlayersGateway players) {
        if (seats == null || players == null) {
            throw new IllegalArgumentException("Player lobby dependencies must not be null");
        }
        this.seats = seats;
        this.players = players;
    }

    public PlayerLobby execute(Optional<String> seatToken) {
        PlayerSeat me = PlayerInputs.seatDigest(seatToken)
                .flatMap(seats::findActiveSeat)
                .orElseThrow(SeatNotFoundException::new);
        return new PlayerLobby(me, players.findActiveBySession(me.participant().sessionId()));
    }
}
