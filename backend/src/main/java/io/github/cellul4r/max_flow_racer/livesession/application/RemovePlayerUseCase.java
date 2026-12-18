package io.github.cellul4r.max_flow_racer.livesession.application;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.LobbyPlayersGateway;

/**
 * FR-034: the host removes a player from their game's lobby at the server
 * time. The player's seat cookie stops working, and their place and nickname
 * are free again. The gateway checks that the game is still in LOBBY under
 * the game's lock, so a removal racing the first round's start cannot slip
 * in after it.
 */
public final class RemovePlayerUseCase {
    private final LobbyPlayersGateway players;
    private final Clock clock;

    public RemovePlayerUseCase(LobbyPlayersGateway players, Clock clock) {
        if (players == null || clock == null) {
            throw new IllegalArgumentException("Remove player dependencies must not be null");
        }
        this.players = players;
        this.clock = clock;
    }

    public void execute(long hostId, long sessionId, long participantId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        SessionInputIds.requirePositive(participantId, "Participant ID");
        players.removeFromLobby(sessionId, hostId, participantId, clock.instant()).throwIfNotRemoved();
    }
}
