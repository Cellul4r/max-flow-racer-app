package io.github.cellul4r.max_flow_racer.livesession.infrastructure.live;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.OptionalLong;
import java.util.Set;

import io.github.cellul4r.max_flow_racer.livesession.application.gateway.host.HostWatchersGateway;

/**
 * Who watches each game's host channel, kept in memory (LS-7c), like
 * {@link InMemoryPlayerConnections}: it fits the one backend instance, and
 * after a restart every game's host counts as away until they watch again.
 * Hosts subscribe rarely, so one lock over both maps is simple and enough.
 */
public final class InMemoryHostWatchers implements HostWatchersGateway {
    /** Game -> its watching subscriptions. */
    private final Map<Long, Set<Watch>> byGame = new HashMap<>();
    /** Connection -> subscription -> the game it watches, since an UNSUBSCRIBE names only the subscription. */
    private final Map<String, Map<String, Long>> byConnection = new HashMap<>();

    private record Watch(String connectionId, String subscriptionId) {
    }

    @Override
    public synchronized boolean watching(long sessionId, String connectionId, String subscriptionId) {
        Set<Watch> watches = byGame.computeIfAbsent(sessionId, game -> new HashSet<>());
        boolean first = watches.isEmpty();
        watches.add(new Watch(connectionId, subscriptionId));
        byConnection.computeIfAbsent(connectionId, connection -> new HashMap<>()).put(subscriptionId, sessionId);
        return first;
    }

    @Override
    public synchronized OptionalLong gameOf(String connectionId, String subscriptionId) {
        Long game = byConnection.getOrDefault(connectionId, Map.of()).get(subscriptionId);
        return game == null ? OptionalLong.empty() : OptionalLong.of(game);
    }

    @Override
    public synchronized Set<Long> gamesOf(String connectionId) {
        return Set.copyOf(byConnection.getOrDefault(connectionId, Map.of()).values());
    }

    @Override
    public synchronized boolean stopped(long sessionId, String connectionId, String subscriptionId) {
        Map<String, Long> subscriptions = byConnection.get(connectionId);
        if (subscriptions == null || !Long.valueOf(sessionId).equals(subscriptions.get(subscriptionId))) {
            return false;
        }
        subscriptions.remove(subscriptionId);
        forgetIfEmpty(connectionId, subscriptions);
        return removeWatches(sessionId, Set.of(new Watch(connectionId, subscriptionId)));
    }

    @Override
    public synchronized boolean stoppedAll(long sessionId, String connectionId) {
        Map<String, Long> subscriptions = byConnection.get(connectionId);
        if (subscriptions == null) {
            return false;
        }
        Set<Watch> stopping = new HashSet<>();
        subscriptions.entrySet().removeIf(subscription -> {
            boolean thisGame = subscription.getValue() == sessionId;
            if (thisGame) {
                stopping.add(new Watch(connectionId, subscription.getKey()));
            }
            return thisGame;
        });
        forgetIfEmpty(connectionId, subscriptions);
        return !stopping.isEmpty() && removeWatches(sessionId, stopping);
    }

    /** Removes the watches; true when they were the game's last. */
    private boolean removeWatches(long sessionId, Set<Watch> stopping) {
        Set<Watch> watches = byGame.get(sessionId);
        if (watches == null || !watches.removeAll(stopping)) {
            return false;
        }
        if (watches.isEmpty()) {
            byGame.remove(sessionId);
            return true;
        }
        return false;
    }

    private void forgetIfEmpty(String connectionId, Map<String, Long> subscriptions) {
        if (subscriptions.isEmpty()) {
            byConnection.remove(connectionId);
        }
    }
}
