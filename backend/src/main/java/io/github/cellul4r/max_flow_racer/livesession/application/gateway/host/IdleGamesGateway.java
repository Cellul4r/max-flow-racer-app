package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.time.Instant;
import java.util.List;

/**
 * What the closing of forgotten games reads and changes (LS-8c). The times it
 * needs, the launch and each round's end, are stored with the game, so
 * nothing is lost on a restart.
 */
public interface IdleGamesGateway {

    /**
     * Unfinished games without a running round where nothing has been played
     * since {@code latest}: their launch and every round's end are at or
     * before it. In launch order.
     */
    List<Long> findGamesIdleSince(Instant latest);

    /**
     * Closes the game if it is due by {@code GameSession#isOpenTooLongAt},
     * asked again under the game's lock: a round that started first keeps its
     * game open. Returns whether this call closed it.
     */
    boolean closeIfOpenTooLong(long gameId, Instant now);
}
