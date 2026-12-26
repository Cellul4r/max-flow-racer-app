package io.github.cellul4r.max_flow_racer.livesession.infrastructure.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.Test;

/** LS-6e: which live connections each player has open, and when their first opens and their last closes. */
class InMemoryPlayerConnectionsTest {
    private final InMemoryPlayerConnections connections = new InMemoryPlayerConnections();

    @Test
    void onlyAPlayersFirstConnectionOpensThem() {
        assertTrue(connections.opened(7, "tab-1"));
        assertFalse(connections.opened(7, "tab-2"));
        assertFalse(connections.opened(7, "tab-1"));

        assertTrue(connections.isConnected(7));
        assertEquals(Set.of("tab-1", "tab-2"), connections.connectionsOf(7));
    }

    @Test
    void onlyAPlayersLastConnectionClosesThem() {
        connections.opened(7, "tab-1");
        connections.opened(7, "tab-2");

        assertFalse(connections.closed(7, "tab-1"));
        assertTrue(connections.isConnected(7));
        assertEquals(Set.of("tab-2"), connections.connectionsOf(7));

        assertTrue(connections.closed(7, "tab-2"));
        assertFalse(connections.isConnected(7));
        assertEquals(Set.of(), connections.connectionsOf(7));
    }

    @Test
    void aConnectionItNeverOpenedClosesNothing() {
        connections.opened(7, "tab-1");

        assertFalse(connections.closed(7, "unknown"));
        assertFalse(connections.closed(99, "tab-1"));
        assertTrue(connections.isConnected(7));
        assertFalse(connections.isConnected(99));
        assertEquals(Set.of(), connections.connectionsOf(99));
    }

    @Test
    void playersAreKeptApart() {
        connections.opened(7, "alex-tab");
        connections.opened(8, "bo-tab");

        assertTrue(connections.closed(7, "alex-tab"));
        assertTrue(connections.isConnected(8));
    }

    @Test
    void theConnectionsHandedOutDoNotChangeLater() {
        connections.opened(7, "tab-1");
        Set<String> seen = connections.connectionsOf(7);

        connections.opened(7, "tab-2");

        assertEquals(Set.of("tab-1"), seen);
    }
}
