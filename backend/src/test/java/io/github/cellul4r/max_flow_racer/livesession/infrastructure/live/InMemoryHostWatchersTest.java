package io.github.cellul4r.max_flow_racer.livesession.infrastructure.live;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.OptionalLong;
import java.util.Set;

import org.junit.jupiter.api.Test;

/**
 * LS-7c: which host connections watch each game's host channel, and when a
 * game's first watcher comes and its last one goes. One connection may watch
 * several games, each under its own subscription.
 */
class InMemoryHostWatchersTest {
    private final InMemoryHostWatchers watchers = new InMemoryHostWatchers();

    @Test
    void onlyAGamesFirstWatcherReportsTheHostCame() {
        assertTrue(watchers.watching(5, "tab-1", "sub-0"));
        assertFalse(watchers.watching(5, "tab-2", "sub-0"));
        assertFalse(watchers.watching(5, "tab-1", "sub-0"));
    }

    @Test
    void onlyAGamesLastWatcherStoppingReportsTheHostWent() {
        watchers.watching(5, "tab-1", "sub-0");
        watchers.watching(5, "tab-2", "sub-0");

        assertFalse(watchers.stopped(5, "tab-1", "sub-0"));
        assertTrue(watchers.stopped(5, "tab-2", "sub-0"));
        assertFalse(watchers.stopped(5, "tab-2", "sub-0"));
    }

    @Test
    void anUnsubscribeIsTracedToItsGame() {
        watchers.watching(5, "tab-1", "sub-0");
        watchers.watching(6, "tab-1", "sub-1");

        assertEquals(OptionalLong.of(5), watchers.gameOf("tab-1", "sub-0"));
        assertEquals(OptionalLong.of(6), watchers.gameOf("tab-1", "sub-1"));
        assertEquals(OptionalLong.empty(), watchers.gameOf("tab-1", "sub-9"));
        assertEquals(OptionalLong.empty(), watchers.gameOf("tab-9", "sub-0"));
    }

    @Test
    void aClosingConnectionStopsWatchingEveryGameItWatched() {
        watchers.watching(5, "tab-1", "sub-0");
        watchers.watching(6, "tab-1", "sub-1");
        watchers.watching(6, "tab-2", "sub-0");

        assertEquals(Set.of(5L, 6L), watchers.gamesOf("tab-1"));
        assertTrue(watchers.stoppedAll(5, "tab-1"));
        assertFalse(watchers.stoppedAll(6, "tab-1"), "tab-2 still watches game 6");

        assertEquals(Set.of(), watchers.gamesOf("tab-1"));
        assertTrue(watchers.stopped(6, "tab-2", "sub-0"));
    }

    @Test
    void twoSubscriptionsOfOneConnectionToOneGameStopTogether() {
        watchers.watching(5, "tab-1", "sub-0");
        watchers.watching(5, "tab-1", "sub-1");

        assertFalse(watchers.stopped(5, "tab-1", "sub-0"));
        assertTrue(watchers.stoppedAll(5, "tab-1"));
    }

    @Test
    void whatItNeverSawStopsNothing() {
        watchers.watching(5, "tab-1", "sub-0");

        assertFalse(watchers.stopped(5, "tab-1", "sub-9"));
        assertFalse(watchers.stopped(6, "tab-1", "sub-0"), "the subscription watches another game");
        assertFalse(watchers.stoppedAll(6, "tab-1"));
        assertFalse(watchers.stoppedAll(5, "tab-9"));
        assertEquals(Set.of(), watchers.gamesOf("tab-9"));
        assertTrue(watchers.stopped(5, "tab-1", "sub-0"));
    }

    @Test
    void theGamesHandedOutDoNotChangeLater() {
        watchers.watching(5, "tab-1", "sub-0");
        Set<Long> seen = watchers.gamesOf("tab-1");

        watchers.watching(6, "tab-1", "sub-1");

        assertEquals(Set.of(5L), seen);
    }
}
