package io.github.cellul4r.max_flow_racer.livesession.application.player;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/** A player as the host's list shows them: with whether they are connected now (FR-095, LS-6e). */
public record HostLobbyPlayer(Participant player, boolean connected) {

    public HostLobbyPlayer {
        if (player == null) {
            throw new IllegalArgumentException("Player must not be null");
        }
    }
}
