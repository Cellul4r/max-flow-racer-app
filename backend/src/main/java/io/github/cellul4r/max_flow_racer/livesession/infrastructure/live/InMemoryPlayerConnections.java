package io.github.cellul4r.max_flow_racer.livesession.infrastructure.live;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.live.PlayerConnectionsGateway;

/**
 * Who is connected, kept in memory (LS-6b, LS-6e). That fits the one backend
 * instance the architecture runs; after a restart every browser reconnects and
 * is counted again. Several instances would need a shared store such as Redis,
 * behind the same port.
 */
public final class InMemoryPlayerConnections implements PlayerConnectionsGateway {
    private final Map<Long, Set<String>> byPlayer = new ConcurrentHashMap<>();

    @Override
    public boolean opened(long participantId, String connectionId) {
        AtomicBoolean first = new AtomicBoolean();
        byPlayer.compute(participantId, (id, connections) -> {
            Set<String> open = connections == null ? ConcurrentHashMap.newKeySet() : connections;
            first.set(open.isEmpty());
            open.add(connectionId);
            return open;
        });
        return first.get();
    }

    @Override
    public boolean closed(long participantId, String connectionId) {
        AtomicBoolean last = new AtomicBoolean();
        byPlayer.computeIfPresent(participantId, (id, connections) -> {
            last.set(connections.remove(connectionId) && connections.isEmpty());
            return connections.isEmpty() ? null : connections;
        });
        return last.get();
    }

    @Override
    public boolean isConnected(long participantId) {
        return byPlayer.containsKey(participantId);
    }

    @Override
    public Set<String> connectionsOf(long participantId) {
        return Set.copyOf(byPlayer.getOrDefault(participantId, Set.of()));
    }
}
