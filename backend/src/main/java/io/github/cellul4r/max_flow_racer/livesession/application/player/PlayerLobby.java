package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.util.List;
import java.util.Objects;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.PlayerSeat;
import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/** What a player sees in the lobby: their own seat and everyone in the game, in join order. */
public record PlayerLobby(PlayerSeat me, List<Participant> players) {

    public PlayerLobby {
        if (me == null || players == null || players.stream().anyMatch(Objects::isNull)) {
            throw new IllegalArgumentException("Player lobby values must not be null");
        }
        players = List.copyOf(players);
    }
}
