package io.github.cellul4r.max_flow_racer.livesession.framework.startup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;

import io.github.cellul4r.max_flow_racer.livesession.application.host.MarkHostsAwayAtStartupUseCase;

/**
 * Marks every unfinished game's host as away when the application starts
 * (LS-7c). It runs once every bean exists, so Flyway has migrated the
 * database, and before the web server and the STOMP broker start, so no host
 * can watch a game first and then be marked away while watching. Spring's
 * ApplicationReadyEvent would come after the server is up, too late.
 */
public class HostsAwayAtStartup implements SmartInitializingSingleton {
    private static final Logger LOG = LoggerFactory.getLogger(HostsAwayAtStartup.class);

    private final MarkHostsAwayAtStartupUseCase markHostsAway;

    public HostsAwayAtStartup(MarkHostsAwayAtStartupUseCase markHostsAway) {
        if (markHostsAway == null) {
            throw new IllegalArgumentException("Mark hosts away use case must not be null");
        }
        this.markHostsAway = markHostsAway;
    }

    @Override
    public void afterSingletonsInstantiated() {
        int marked = markHostsAway.execute();
        if (marked > 0) {
            LOG.info("Counted the host of {} unfinished game(s) as away until they watch again", marked);
        }
    }
}
