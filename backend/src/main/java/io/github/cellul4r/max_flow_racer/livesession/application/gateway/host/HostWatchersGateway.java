package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.util.OptionalLong;
import java.util.Set;

/**
 * Which host connections watch each game's host channel now (LS-7c), by
 * STOMP session ID and subscription ID. A host is present for a game while
 * any one watches it, so a second tab, or one of two tabs closing, changes
 * nothing. One connection may watch several games.
 *
 * <p>Each answer is about one game, so the caller can ask it and write the
 * change while it holds that game's lock: a disconnect and a quick
 * reconnect are then written in the order they happened.
 */
public interface HostWatchersGateway {

    /** Records a watching subscription; true when it is the game's first watcher, so the host just came. */
    boolean watching(long sessionId, String connectionId, String subscriptionId);

    /** The game this subscription watches; empty when it watches none. */
    OptionalLong gameOf(String connectionId, String subscriptionId);

    /** The games this connection watches now, as a copy. */
    Set<Long> gamesOf(String connectionId);

    /** Forgets one subscription to this game; true when it was the game's last watcher, so the host just went. */
    boolean stopped(long sessionId, String connectionId, String subscriptionId);

    /** Forgets every subscription of this connection to this game; true when it held the game's last watcher. */
    boolean stoppedAll(long sessionId, String connectionId);
}
