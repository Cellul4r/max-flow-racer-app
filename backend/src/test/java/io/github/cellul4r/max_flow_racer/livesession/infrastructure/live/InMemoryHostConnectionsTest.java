package io.github.cellul4r.max_flow_racer.livesession.infrastructure.live;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnection;

/** HOST-AUTH HA-4: which host pages are connected now. */
class InMemoryHostConnectionsTest {
    private static final HostConnection LAPTOP = new HostConnection("laptop", "anns-login");
    private static final HostConnection PROJECTOR = new HostConnection("projector", "anns-login");

    private final InMemoryHostConnections connections = new InMemoryHostConnections();

    @Test
    void listsAPageFromOpeningToClosing() {
        connections.opened(LAPTOP);
        connections.opened(PROJECTOR);
        assertEquals(Set.of(LAPTOP, PROJECTOR), Set.copyOf(connections.open()));

        connections.closed("laptop");

        assertEquals(List.of(PROJECTOR), connections.open());
    }

    @Test
    void closingAPageThatIsNotListedChangesNothing() {
        connections.opened(LAPTOP);

        connections.closed("projector");

        assertEquals(List.of(LAPTOP), connections.open());
    }

    /** Closing a page while the list is read is what the regular look does. */
    @Test
    void pagesMayCloseWhileTheListIsRead() {
        connections.opened(LAPTOP);
        connections.opened(PROJECTOR);

        for (HostConnection open : connections.open()) {
            connections.closed(open.connectionId());
        }

        assertEquals(List.of(), connections.open());
    }
}
