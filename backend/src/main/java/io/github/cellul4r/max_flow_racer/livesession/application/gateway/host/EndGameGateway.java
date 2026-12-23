package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.time.Instant;
import java.util.Optional;

/** How the host ends their game before its last round (LS-8d, FR-101). */
public interface EndGameGateway {

    /**
     * Ends the game now, in one transaction under the game's lock. A running
     * round ends with it, the way the host's "End round" ends it: unfinished
     * players get no points and finishers keep theirs. A finished game stays
     * as it is. Empty when the game is missing or hosted by someone else.
     */
    Optional<EndedGame> endGameByHost(long sessionId, long hostId, Instant now);
}
