package io.github.cellul4r.max_flow_racer.livesession.application.gateway.player;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.domain.player.Participant;

/** The players in one game's lobby, as the host and the players see them. */
public interface LobbyPlayersGateway {

    /** The session's active players in join order; removed players are left out. */
    List<Participant> findActiveBySession(long sessionId);

    /**
     * Removes an active player of the host's game at the given time, only
     * while the game is still in LOBBY (FR-034). Locks the game first, so a
     * removal and the start of the first round take turns: whichever comes
     * second sees what the first one did. Changes nothing unless it answers
     * {@link RemoveResult#REMOVED}.
     */
    RemoveResult removeFromLobby(long sessionId, long hostId, long participantId, Instant removedAt);
}
