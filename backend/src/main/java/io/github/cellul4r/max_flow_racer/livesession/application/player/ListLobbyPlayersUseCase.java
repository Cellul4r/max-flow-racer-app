package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.application.error.game.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.game.SessionInputIds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.game.LoadGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.PlayerConnectionsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;

/**
 * The host sees the active players in their game's lobby, in join order, and
 * whether each is connected now (FR-095, LS-6e), so a reloaded host page is
 * right before the next PLAYER_CONNECTION; anyone else's game looks missing.
 */
public final class ListLobbyPlayersUseCase {
    private final LoadGameSessionGateway sessions;
    private final LobbyPlayersGateway players;
    private final PlayerConnectionsGateway connections;

    public ListLobbyPlayersUseCase(LoadGameSessionGateway sessions, LobbyPlayersGateway players,
            PlayerConnectionsGateway connections) {
        if (sessions == null || players == null || connections == null) {
            throw new IllegalArgumentException("Lobby players dependencies must not be null");
        }
        this.sessions = sessions;
        this.players = players;
        this.connections = connections;
    }

    public List<HostLobbyPlayer> execute(long hostId, long sessionId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        sessions.findByIdAndHostId(sessionId, hostId).orElseThrow(GameSessionNotFoundException::new);
        return players.findActiveBySession(sessionId).stream()
                .map(player -> new HostLobbyPlayer(player, connections.isConnected(player.id())))
                .toList();
    }
}
