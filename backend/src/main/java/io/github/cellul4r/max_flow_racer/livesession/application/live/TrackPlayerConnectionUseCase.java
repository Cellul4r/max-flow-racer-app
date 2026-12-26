package io.github.cellul4r.max_flow_racer.livesession.application.live;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.PlayerConnectionsGateway;

/**
 * Keeps track of players' live connections and tells the host when a player
 * comes or goes (FR-095, LS-6e): on their first open connection and on their
 * last closed one, so a second tab or one of two tabs closing says nothing.
 * It is announced at once (owner, 2026-12-21); a page reload shows as a short
 * drop, which the host's page may soften.
 */
public final class TrackPlayerConnectionUseCase {
    private final PlayerConnectionsGateway connections;
    private final LiveUpdatesGateway live;

    public TrackPlayerConnectionUseCase(PlayerConnectionsGateway connections, LiveUpdatesGateway live) {
        if (connections == null || live == null) {
            throw new IllegalArgumentException("Connection tracking dependencies must not be null");
        }
        this.connections = connections;
        this.live = live;
    }

    public void connected(LiveViewer.Player player, String connectionId) {
        requireInputs(player, connectionId);
        if (connections.opened(player.participantId(), connectionId)) {
            live.playerConnectionChanged(player.sessionId(), player.participantId(), true);
        }
    }

    public void disconnected(LiveViewer.Player player, String connectionId) {
        requireInputs(player, connectionId);
        if (connections.closed(player.participantId(), connectionId)) {
            live.playerConnectionChanged(player.sessionId(), player.participantId(), false);
        }
    }

    private static void requireInputs(LiveViewer.Player player, String connectionId) {
        if (player == null || connectionId == null || connectionId.isBlank()) {
            throw new IllegalArgumentException("Player and connection ID must be given");
        }
    }
}
