package io.github.cellul4r.max_flow_racer.livesession.application;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.livesession.application.error.GameSessionNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.NotInLobbyException;
import io.github.cellul4r.max_flow_racer.livesession.application.error.ParticipantNotFoundException;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LoadGameSessionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LobbyPlayersGateway;
import io.github.cellul4r.max_flow_racer.livesession.domain.GameSession;
import io.github.cellul4r.max_flow_racer.livesession.domain.SessionState;

/**
 * FR-034: the host removes a player from their game's lobby at the server
 * time. The player's seat cookie stops working, and their place and nickname
 * are free again.
 */
public final class RemovePlayerUseCase {
    private final LoadGameSessionGateway sessions;
    private final LobbyPlayersGateway players;
    private final Clock clock;

    public RemovePlayerUseCase(LoadGameSessionGateway sessions, LobbyPlayersGateway players, Clock clock) {
        if (sessions == null || players == null || clock == null) {
            throw new IllegalArgumentException("Remove player dependencies must not be null");
        }
        this.sessions = sessions;
        this.players = players;
        this.clock = clock;
    }

    public void execute(long hostId, long sessionId, long participantId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        SessionInputIds.requirePositive(participantId, "Participant ID");
        GameSession session = sessions.findByIdAndHostId(sessionId, hostId)
                .orElseThrow(GameSessionNotFoundException::new);
        if (session.state() != SessionState.LOBBY) {
            throw NotInLobbyException.forRemoval();
        }
        if (!players.removeIfActive(sessionId, participantId, clock.instant())) {
            throw new ParticipantNotFoundException();
        }
    }
}
