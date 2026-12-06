package io.github.cellul4r.max_flow_racer.livesession.application;

import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.application.error.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.Participant;

/** The host sees the active players in their game's lobby, in join order; anyone else's game looks missing. */
public final class ListLobbyPlayersUseCase {
    private final LoadGameSessionGateway sessions;
    private final LobbyPlayersGateway players;

    public ListLobbyPlayersUseCase(LoadGameSessionGateway sessions, LobbyPlayersGateway players) {
        if (sessions == null || players == null) {
            throw new IllegalArgumentException("Lobby players dependencies must not be null");
        }
        this.sessions = sessions;
        this.players = players;
    }

    public List<Participant> execute(long hostId, long sessionId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        sessions.findByIdAndHostId(sessionId, hostId).orElseThrow(GameSessionNotFoundException::new);
        return players.findActiveBySession(sessionId);
    }
}
