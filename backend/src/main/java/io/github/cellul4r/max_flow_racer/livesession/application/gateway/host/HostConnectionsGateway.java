package io.github.cellul4r.max_flow_racer.livesession.application.gateway.host;

import java.util.List;

/**
 * The host pages that are connected now with a login (HOST-AUTH HA-4), so
 * they can be closed when it ends. A development host has no login and isn't
 * listed.
 */
public interface HostConnectionsGateway {

    void opened(HostConnection connection);

    /** Closing one that isn't listed changes nothing. */
    void closed(String connectionId);

    /** A copy, so connections may open and close while it is read. */
    List<HostConnection> open();
}
