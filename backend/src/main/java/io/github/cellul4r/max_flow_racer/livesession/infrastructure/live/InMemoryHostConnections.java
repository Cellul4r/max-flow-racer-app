package io.github.cellul4r.max_flow_racer.livesession.infrastructure.live;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnection;
import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostConnectionsGateway;

/**
 * The connected host pages, kept in memory like {@link InMemoryPlayerConnections}.
 * A connection lives in the backend instance it was opened on, so each
 * instance looks after its own.
 */
public final class InMemoryHostConnections implements HostConnectionsGateway {
    private final Map<String, HostConnection> byId = new ConcurrentHashMap<>();

    @Override
    public void opened(HostConnection connection) {
        byId.put(connection.connectionId(), connection);
    }

    @Override
    public void closed(String connectionId) {
        byId.remove(connectionId);
    }

    @Override
    public List<HostConnection> open() {
        return List.copyOf(byId.values());
    }
}
