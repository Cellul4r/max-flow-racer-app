package io.github.cellul4r.max_flow_racer.livesession.presentation.live;

/** PLAYER_CONNECTION's data (LS-6e): which player came or went. */
public record PlayerConnection(long playerId, boolean connected) {
}
