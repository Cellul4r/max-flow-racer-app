package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.time.Instant;
import java.util.Optional;

import io.github.cellul4r.max_flow_racer.livesession.domain.game.HostAbsence;

/**
 * Stores whether a game's host is present (LS-7c, FR-104 to FR-106). Each
 * change runs in its own adapter-owned transaction that locks the game's
 * row and asks {@code GameSession}, so it takes turns with the host's other
 * actions and with the closing job. Another host's game or a missing game
 * changes nothing.
 */
public interface HostPresenceGateway {

    /** The host's last watcher of the game left now; an earlier absence and a finished game are kept. */
    void hostLeft(long sessionId, long hostId, Instant now);

    /** The host watches the game again; returns the absence this ended, empty when they were not away. */
    Optional<HostAbsence> hostReturned(long sessionId, long hostId);

    /**
     * After a restart nobody is watching: counts the host of every unfinished
     * game whose host was present as away from now; returns how many.
     */
    int markHostsAwayAt(Instant now);
}
