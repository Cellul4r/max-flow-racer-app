package io.github.cellul4r.max_flow_racer.livesession.application.player;

import java.time.Clock;

import io.github.cellul4r.max_flow_racer.livesession.application.game.SessionInputIds;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.LiveUpdatesGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.player.LobbyPlayersGateway;

/**
 * FR-034: the host removes a player from their game's lobby at the server
 * time. The player's seat cookie stops working, and their place and nickname
 * are free again. The gateway checks that the game is still in LOBBY under
 * the game's lock, so a removal racing the first round's start cannot slip
 * in after it. The removal is announced to the game, and the removed player
 * is told (LS-6b).
 */
public final class RemovePlayerUseCase {
    private final LobbyPlayersGateway players;
    private final Clock clock;
    private final LiveUpdatesGateway live;

    public RemovePlayerUseCase(LobbyPlayersGateway players, Clock clock, LiveUpdatesGateway live) {
        if (players == null || clock == null || live == null) {
            throw new IllegalArgumentException("Remove player dependencies must not be null");
        }
        this.players = players;
        this.clock = clock;
        this.live = live;
    }

    public void execute(long hostId, long sessionId, long participantId) {
        SessionInputIds.requirePositive(hostId, "Host ID");
        SessionInputIds.requirePositive(sessionId, "Session ID");
        SessionInputIds.requirePositive(participantId, "Participant ID");
        players.removeFromLobby(sessionId, hostId, participantId, clock.instant()).throwIfNotRemoved();
        live.playerRemoved(sessionId, participantId);
    }
}
