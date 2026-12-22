package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.time.Instant;
import java.util.List;

/**
 * What the closing job reads and changes (LS-7d, FR-106 to FR-109). When a
 * host left is stored with the game, not kept in memory, so after a restart
 * the first tick still finds the games whose time has run out.
 */
public interface AbandonedGamesGateway {

    /** Unfinished games whose host has been away since {@code latest} or longer, the longest away first. */
    List<AwayHost> findHostsAwaySince(Instant latest);

    /** Whether this same absence goes on: the host has not come back and the game is unfinished. */
    boolean isStillAway(AwayHost host);

    /**
     * Closes the game for its absent host if it is due by
     * {@code GameSession#isDueToCloseAt}, asked again under the game's lock:
     * a host who came back first keeps their game, and a running round is
     * never cut short. Returns whether this call closed it.
     */
    boolean closeIfDue(long gameId, Instant now);
}
