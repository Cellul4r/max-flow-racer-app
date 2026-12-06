package io.github.cellul4r.max_flow_racer.livesession.application.gateway;

import java.time.Instant;
import java.util.List;

import io.github.cellul4r.max_flow_racer.livesession.domain.Participant;

/** The players in one game's lobby, as the host and the players see them. */
public interface LobbyPlayersGateway {

    /** The session's active players in join order; removed players are left out. */
    List<Participant> findActiveBySession(long sessionId);

    /**
     * Marks an active player of the session as removed at the given time.
     * Returns false, changing nothing, when no active player of that session
     * has the ID.
     */
    boolean removeIfActive(long sessionId, long participantId, Instant removedAt);
}
