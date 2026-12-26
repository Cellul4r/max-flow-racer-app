package io.github.cellul4r.max_flow_racer.livesession.application.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnection;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostLoginsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.UnfinishedGamesGateway;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryHostConnections;
import io.github.cellul4r.max_flow_racer.livesession.infrastructure.live.InMemoryHostWatchers;

/**
 * HOST-AUTH HA-4: the regular look at every open host page. Ann's page watches
 * game 5, which goes on, and Ben's page watches game 6, which is finished.
 */
class CheckHostLoginsUseCaseTest {
    private static final long RUNNING_GAME = 5;
    private static final long FINISHED_GAME = 6;

    private final InMemoryHostConnections connections = new InMemoryHostConnections();
    private final InMemoryHostWatchers watchers = new InMemoryHostWatchers();
    private final UnfinishedGamesGateway games = ids -> ids.contains(RUNNING_GAME);
    private final Logins logins = new Logins();
    private final List<String> closed = new ArrayList<>();
    private final CheckHostLoginsUseCase check =
            new CheckHostLoginsUseCase(connections, watchers, games, logins, closed::add);

    @BeforeEach
    void annAndBenHaveTheirPagesOpen() {
        connections.opened(new HostConnection("anns-page", "anns-login"));
        watchers.watching(RUNNING_GAME, "anns-page", "sub-0");
        connections.opened(new HostConnection("bens-page", "bens-login"));
        watchers.watching(FINISHED_GAME, "bens-page", "sub-0");
        logins.valid.addAll(Set.of("anns-login", "bens-login"));
    }

    @Test
    void pagesOfValidLoginsStayOpen() {
        check.execute();

        assertEquals(List.of(), closed);
    }

    @Test
    void everyPageOfALoginThatEndedIsClosed() {
        connections.opened(new HostConnection("anns-second-page", "anns-login"));
        logins.valid.remove("anns-login");

        check.execute();

        assertEquals(Set.of("anns-page", "anns-second-page"), Set.copyOf(closed));
    }

    @Test
    void onlyAPageThatWatchesAnUnfinishedGameKeepsItsHostLoggedIn() {
        connections.opened(new HostConnection("idle-page", "idle-login"));
        logins.valid.add("idle-login");

        check.execute();

        assertEquals(List.of("anns-login"), logins.kept);
    }

    /** The database may be busy for a moment. */
    @Test
    void oneFailureKeepsNobodyElseConnected() {
        logins.failing.add("anns-login");
        logins.valid.remove("bens-login");

        check.execute();

        assertEquals(List.of("bens-page"), closed);
    }

    @Test
    void needsEverythingItAsks() {
        assertThrows(IllegalArgumentException.class,
                () -> new CheckHostLoginsUseCase(null, watchers, games, logins, closed::add));
        assertThrows(IllegalArgumentException.class,
                () -> new CheckHostLoginsUseCase(connections, null, games, logins, closed::add));
        assertThrows(IllegalArgumentException.class,
                () -> new CheckHostLoginsUseCase(connections, watchers, null, logins, closed::add));
        assertThrows(IllegalArgumentException.class,
                () -> new CheckHostLoginsUseCase(connections, watchers, games, null, closed::add));
        assertThrows(IllegalArgumentException.class,
                () -> new CheckHostLoginsUseCase(connections, watchers, games, logins, null));
    }

    private static final class Logins implements HostLoginsGateway {
        private final Set<String> valid = new HashSet<>();
        private final Set<String> failing = new HashSet<>();
        private final List<String> kept = new ArrayList<>();

        @Override
        public boolean isLoggedIn(String loginId) {
            if (failing.contains(loginId)) {
                throw new IllegalStateException("The database is busy");
            }
            return valid.contains(loginId);
        }

        @Override
        public boolean keepLoggedIn(String loginId) {
            boolean loggedIn = isLoggedIn(loginId);
            if (loggedIn) {
                kept.add(loginId);
            }
            return loggedIn;
        }
    }
}
