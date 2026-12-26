package io.github.cellul4r.max_flow_racer.livesession.application.host;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.CloseHostConnectionGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnection;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnectionsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostLoginsGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostWatchersGateway;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.UnfinishedGamesGateway;

/**
 * One regular look at every host page that is connected (HOST-AUTH HA-4). A
 * request shows its login each time, but a live connection shows it only
 * when it opens. So this closes the connections whose login has ended since,
 * however it ended: logging out, a changed password, or its time being over.
 *
 * <p>A page that watches an unfinished game counts as activity of its host,
 * who may explain at the board for longer than the 30 minutes without
 * sending a request (owner, 2026-12-24). A page of a finished game doesn't.
 *
 * <p>A page that cannot be checked is logged and checked again next time,
 * while the others go on.
 */
public final class CheckHostLoginsUseCase {
    private static final Logger LOG = LoggerFactory.getLogger(CheckHostLoginsUseCase.class);

    private final HostConnectionsGateway connections;
    private final HostWatchersGateway watchers;
    private final UnfinishedGamesGateway games;
    private final HostLoginsGateway logins;
    private final CloseHostConnectionGateway close;

    public CheckHostLoginsUseCase(HostConnectionsGateway connections, HostWatchersGateway watchers,
            UnfinishedGamesGateway games, HostLoginsGateway logins, CloseHostConnectionGateway close) {
        if (connections == null || watchers == null || games == null || logins == null || close == null) {
            throw new IllegalArgumentException("Check host logins dependencies must not be null");
        }
        this.connections = connections;
        this.watchers = watchers;
        this.games = games;
        this.logins = logins;
        this.close = close;
    }

    public void execute() {
        for (HostConnection page : connections.open()) {
            try {
                if (!isLoggedIn(page)) {
                    close.loginEnded(page.connectionId());
                }
            } catch (RuntimeException failure) {
                LOG.error("The login of live connection {} could not be checked; the next look tries again",
                        page.connectionId(), failure);
            }
        }
    }

    private boolean isLoggedIn(HostConnection page) {
        return isHosting(page) ? logins.keepLoggedIn(page.loginId()) : logins.isLoggedIn(page.loginId());
    }

    private boolean isHosting(HostConnection page) {
        return games.anyUnfinished(watchers.gamesOf(page.connectionId()));
    }
}
