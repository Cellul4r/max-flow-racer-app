package io.github.cellul4r.max_flow_racer.livesession.framework.startup;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.SmartInitializingSingleton;

import io.github.cellul4r.max_flow_racer.livesession.application.host.MarkHostsAwayAtStartupUseCase;

/**
 * LS-7c: hosts are marked away once every bean exists, before the web server
 * and the STOMP broker start, so no host can watch a game first and then be
 * marked away while watching.
 */
class HostsAwayAtStartupTest {

    @Test
    void runsOnceTheBeansExistAndBeforeTheServerStarts() {
        MarkHostsAwayAtStartupUseCase markHostsAway = mock(MarkHostsAwayAtStartupUseCase.class);
        HostsAwayAtStartup startup = new HostsAwayAtStartup(markHostsAway);

        startup.afterSingletonsInstantiated();

        assertInstanceOf(SmartInitializingSingleton.class, startup);
        verify(markHostsAway).execute();
    }

    @Test
    void refusesAMissingUseCase() {
        assertThrows(IllegalArgumentException.class, () -> new HostsAwayAtStartup(null));
    }
}
