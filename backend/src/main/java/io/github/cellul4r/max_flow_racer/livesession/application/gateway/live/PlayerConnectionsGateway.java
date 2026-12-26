package io.github.cellul4r.max_flow_racer.livesession.application.gateway.live;

import java.util.Set;

/**
 * Which live connections each player has open now (LS-6b, LS-6e), by STOMP
 * session ID. A player may have several tabs; they count as connected while
 * any one is open. {@link #opened} and {@link #closed} say whether the player
 * just came or just went, decided atomically, so exactly one of several tabs
 * opening or closing at once reports it.
 */
public interface PlayerConnectionsGateway {

    /** Records an open connection; true when it is the player's first, so they just came. */
    boolean opened(long participantId, String connectionId);

    /** Forgets a closed connection; true when it was the player's last, so they just went. */
    boolean closed(long participantId, String connectionId);

    boolean isConnected(long participantId);

    /** The player's open connections now, as a copy; empty when they have none. */
    Set<String> connectionsOf(long participantId);
}
